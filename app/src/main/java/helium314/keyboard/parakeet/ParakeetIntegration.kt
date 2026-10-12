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
 * Called from LatinIME: a returned `false` means "not handled", and the caller falls back
 * to the system-provided voice input (switchToShortcutIme).
 */
object ParakeetIntegration {
    @JvmStatic
    fun onVoiceKeyPressed(ime: LatinIME): Boolean {
        val context = ime.applicationContext
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(ime, ime.getString(R.string.parakeet_no_permission), Toast.LENGTH_SHORT).show()
            return false
        }
        if (!ParakeetModelManager.isModelReady(context)) {
            Toast.makeText(ime, ime.getString(R.string.parakeet_no_model), Toast.LENGTH_SHORT).show()
            return false
        }
        ParakeetVoiceController.toggle(context, listener(ime))
        return true
    }

    /** Recording must never survive the input view going away. */
    @JvmStatic
    fun onInputViewFinished() {
        ParakeetVoiceController.cancel()
    }

    private fun listener(ime: LatinIME) = object : ParakeetVoiceController.Listener {
        override fun onStateChanged(state: ParakeetVoiceController.State, elapsedSeconds: Int) {
            ime.suggestionStripView?.onParakeetState(state, elapsedSeconds)
        }

        override fun onResult(text: String) {
            ime.onTextInput("$text ")
        }

        override fun onError(message: String) {
            ime.suggestionStripView?.onParakeetMessage(message)
        }
    }
}
