// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.parakeet

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R

/**
 * Connects the keyboard's voice key to the in-process Parakeet dictation pipeline.
 *
 * The voice key belongs to Parakeet even when dictation cannot start. Never hand it to
 * another shortcut IME, whose behavior and media capture are outside this keyboard.
 */
object ParakeetIntegration {
    private const val TAG = "ParakeetDBG"

    @JvmStatic
    fun onVoiceKeyPressed(ime: LatinIME) {
        val context = ime.applicationContext
        android.util.Log.d(TAG, "voice key pressed; state=${ParakeetVoiceController.state}")
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            android.util.Log.d(TAG, "no microphone permission")
            Toast.makeText(ime, ime.getString(R.string.parakeet_no_permission), Toast.LENGTH_SHORT).show()
            return
        }
        if (!ParakeetModelManager.isModelReady(context)) {
            android.util.Log.d(TAG, "model missing")
            Toast.makeText(ime, ime.getString(R.string.parakeet_no_model), Toast.LENGTH_SHORT).show()
            return
        }
        android.util.Log.d(TAG, "toggling controller")
        ParakeetVoiceController.toggle(context, listener(ime))
    }

    /** Recording must never survive the input view going away. */
    @JvmStatic
    fun onInputViewFinished() {
        ParakeetVoiceController.cancel()
    }

    private fun listener(ime: LatinIME) = object : ParakeetVoiceController.Listener {
        override fun onStateChanged(state: ParakeetVoiceController.State, elapsedSeconds: Int) {
            android.util.Log.d("ParakeetDBG", "state=$state elapsed=$elapsedSeconds strip=${ime.suggestionStripView != null}")
            ime.suggestionStripView?.onParakeetState(state, elapsedSeconds)
        }

        override fun onResult(text: String) {
            android.util.Log.d("ParakeetDBG", "result: ${text.length} chars")
            ime.onTextInput("$text ")
        }

        override fun onError(message: String) {
            android.util.Log.d("ParakeetDBG", "error: $message")
            val resId = when (message) {
                "Parakeet model not installed" -> R.string.parakeet_no_model
                "No speech detected" -> R.string.parakeet_no_speech
                else -> null
            }
            val text = if (resId != null) ime.getString(resId) else message
            Toast.makeText(ime, text, Toast.LENGTH_SHORT).show()
        }
    }
}
