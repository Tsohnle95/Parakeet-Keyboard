// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.parakeet

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * In-process dictation: microphone capture -> Parakeet TDT decode -> text callback.
 *
 * Runs entirely inside the keyboard process; nothing takes over the screen.
 * One-shot recordings are capped at 60 s, same as the original "Parakeet Voice" app.
 */
object ParakeetVoiceController {
    enum class State { IDLE, LISTENING, TRANSCRIBING }

    interface Listener {
        /** Called on the main thread. */
        fun onStateChanged(state: State, elapsedSeconds: Int)

        /** Called on the main thread with the recognized text. */
        fun onResult(text: String)

        /** Called on the main thread; [message] is user-displayable. */
        fun onError(message: String)
    }

    const val SAMPLE_RATE = 16_000
    private const val READ_CHUNK = 512
    private const val MAX_SAMPLES = 60 * SAMPLE_RATE

    @Volatile
    var state: State = State.IDLE
        private set

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val main = Handler(Looper.getMainLooper())
    private var listener: Listener? = null
    private var capture: Capture? = null
    private var captureJob: Job? = null
    private var session = 0
    private var startedAtMs = 0L

    fun toggle(context: Context, listener: Listener) {
        when (state) {
            State.IDLE -> start(context, listener)
            State.LISTENING -> stop()
            State.TRANSCRIBING -> Unit // decoding finishes on its own; ignore taps
        }
    }

    fun start(context: Context, listener: Listener) {
        if (state != State.IDLE) return
        this.listener = listener
        val appContext = context.applicationContext
        if (!ParakeetModelManager.isModelReady(appContext)) {
            listener.onError("Parakeet model not installed")
            return
        }
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = try {
            @Suppress("MissingPermission")
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(if (minBuf > 0) minBuf * 2 else 0, READ_CHUNK * 8),
            )
        } catch (t: Throwable) {
            listener.onError("Microphone unavailable")
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            listener.onError("Microphone unavailable")
            return
        }
        try {
            record.startRecording()
        } catch (t: Throwable) {
            record.release()
            listener.onError("Could not start microphone")
            return
        }
        val cap = Capture(record)
        capture = cap
        state = State.LISTENING
        startedAtMs = SystemClock.elapsedRealtime()
        session++
        val mySession = session
        listener.onStateChanged(State.LISTENING, 0)

        captureJob = scope.launch(Dispatchers.IO) {
            val ticker = launch {
                while (isActive) {
                    delay(1_000)
                    if (mySession != session || state != State.LISTENING) break
                    val elapsed = elapsedSeconds()
                    main.post { if (mySession == session) listener?.onStateChanged(State.LISTENING, elapsed) }
                }
            }
            var failed = false
            val buffer = ShortArray(READ_CHUNK)
            try {
                while (mySession == session && state == State.LISTENING) {
                    val n = record.read(buffer, 0, buffer.size)
                    if (n < 0) {
                        // a deliberately stopped AudioRecord reports an error on the pending read
                        if (state == State.LISTENING) throw IllegalStateException("AudioRecord.read failed: $n")
                        break
                    }
                    if (n == 0) continue
                    val samples = FloatArray(n) { buffer[it] / 32768.0f }
                    if (!cap.retain(samples)) stop() // 60 s cap: stop and transcribe what we have
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                failed = true
                if (mySession == session) {
                    state = State.IDLE
                    main.post { if (mySession == session) listener?.onError("Voice input failed") }
                }
            } finally {
                ticker.cancel()
                releaseRecord(cap)
            }
            if (failed || mySession != session) return@launch
            capture = null
            val samples = cap.snapshot()
            if (samples == null) {
                state = State.IDLE
                main.post { if (mySession == session) listener?.onError("No speech detected") }
                return@launch
            }
            state = State.TRANSCRIBING
            val elapsed = elapsedSeconds()
            main.post { if (mySession == session) listener?.onStateChanged(State.TRANSCRIBING, elapsed) }
            val text = transcribe(appContext, samples)
            if (mySession != session) return@launch
            state = State.IDLE
            main.post {
                if (mySession != session) return@post
                if (text.isNullOrBlank()) listener?.onError("No speech detected") else listener?.onResult(text)
            }
        }
    }

    /** Stops capture; decoding and result delivery continue asynchronously. Safe from any thread. */
    fun stop() {
        if (state != State.LISTENING) return
        state = State.TRANSCRIBING
        capture?.record?.let { runCatching { it.stop() } }
        val elapsed = elapsedSeconds()
        main.post { listener?.onStateChanged(State.TRANSCRIBING, elapsed) }
    }

    /** Aborts everything; no result is delivered. Safe to call when idle. */
    fun cancel() {
        if (state == State.IDLE && captureJob == null) return
        session++
        state = State.IDLE
        capture?.record?.let { runCatching { it.stop() } }
        captureJob?.cancel()
        captureJob = null
        capture?.let { releaseRecord(it) }
        capture = null
        listener = null
    }

    private suspend fun transcribe(context: Context, samples: FloatArray): String? = try {
        withContext(Dispatchers.Default) {
            val recognizer = ParakeetModelManager.getOrCreateRecognizer(context)
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                recognizer.decode(stream)
                recognizer.getResult(stream).text.trim()
            } finally {
                stream.release()
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        null
    }

    private fun elapsedSeconds() = ((SystemClock.elapsedRealtime() - startedAtMs) / 1000).toInt()

    private fun releaseRecord(cap: Capture) {
        runCatching { cap.record.stop() }
        runCatching { cap.record.release() }
    }

    private class Capture(val record: AudioRecord) {
        private val samples = FloatArray(MAX_SAMPLES)
        private var count = 0

        @Synchronized
        fun retain(chunk: FloatArray): Boolean {
            val amount = minOf(chunk.size, samples.size - count)
            if (amount <= 0) return false
            System.arraycopy(chunk, 0, samples, count, amount)
            count += amount
            return amount == chunk.size
        }

        @Synchronized
        fun snapshot(): FloatArray? = if (count == 0) null else samples.copyOf(count)
    }
}
