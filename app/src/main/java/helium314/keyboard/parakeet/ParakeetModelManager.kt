// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.parakeet

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.getFeatureConfig
import java.io.File

/**
 * Locates the on-device Parakeet TDT model used by the dictation pipeline.
 *
 * Expected layout (same as the original "Parakeet Voice" app, see the parakeet-voice repo):
 *   <files>/models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8/{encoder,decoder,joiner}.int8.onnx, tokens.txt
 *   <files>/models/silero_vad.onnx
 */
object ParakeetModelManager {
    const val MODEL_DIR_NAME = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8"
    const val VAD_FILE = "silero_vad.onnx"
    private val PARAKEET_FILES = listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt")

    @Volatile
    private var cachedRecognizer: OfflineRecognizer? = null

    fun modelsRoot(context: Context): File = File(context.filesDir, "models")

    fun parakeetDir(context: Context): File = File(modelsRoot(context), MODEL_DIR_NAME)

    fun vadFile(context: Context): File = File(modelsRoot(context), VAD_FILE)

    fun isModelReady(context: Context): Boolean {
        val dir = parakeetDir(context)
        if (!PARAKEET_FILES.all { File(dir, it).let { f -> f.exists() && f.length() > 0 } }) return false
        val vad = vadFile(context)
        return vad.exists() && vad.length() > 0
    }

    fun getOrCreateRecognizer(context: Context): OfflineRecognizer {
        cachedRecognizer?.let { return it }
        synchronized(this) {
            cachedRecognizer?.let { return it }
            val dir = parakeetDir(context.applicationContext).absolutePath
            val modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = "$dir/encoder.int8.onnx",
                    decoder = "$dir/decoder.int8.onnx",
                    joiner = "$dir/joiner.int8.onnx",
                ),
                numThreads = 2,
                provider = "cpu",
                modelType = "nemo_transducer",
                tokens = "$dir/tokens.txt",
            )
            val config = OfflineRecognizerConfig(
                featConfig = getFeatureConfig(sampleRate = 16_000, featureDim = 80),
                modelConfig = modelConfig,
            )
            val recognizer = OfflineRecognizer(assetManager = null, config = config)
            cachedRecognizer = recognizer
            return recognizer
        }
    }
}
