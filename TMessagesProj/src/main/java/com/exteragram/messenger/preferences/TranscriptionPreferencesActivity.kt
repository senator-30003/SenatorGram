/*

 This is the source code of senatorGram for Android.

 Based on exteraGram, licensed under the GNU GPL v. 3 or later,
 with the additional terms in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.view.View
import com.exteragram.messenger.*
import com.exteragram.messenger.speech.VoiceRecognitionController
import com.exteragram.messenger.speech.ui.RecognitionModelDialogs
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

/**
 * senatorGram: экран «Расшифровка звука» — как в официальном Telegram.
 *
 * Всё распознавание идёт на телефоне (Vosk): голос никуда не отправляется.
 */
class TranscriptionPreferencesActivity : BasePreferencesActivity() {

    private enum class TrItem {
        INFO_DICTATION,
        INFO_PRIVACY,
        LIVE_TRANSCRIBE,
        AUTO_TRANSCRIBE,
        LANG_AUTO,
        LANG_RU,
        LANG_UK,
        LANG_EN,
        LANG_FR,
        DELETE_MODELS
    }

    override fun getTitle(): String = getString(R.string.AudioTranscription)

    private val downloadedModels: List<VoiceRecognitionController.RecognitionModel>
        get() = VoiceRecognitionController.getInstance().listDownloadedModels("vosk")

    private fun isDownloaded(language: String): Boolean =
        downloadedModels.any { it.language == language }

    private fun languageValue(language: String): CharSequence {
        return when {
            !isDownloaded(language) -> getString(R.string.RecognitionDownload)
            recognitionLanguage == language ->
                getString(R.string.RecognitionModelDownloaded) + " \u2713"
            else -> getString(R.string.RecognitionChoose)
        }
    }

    private fun systemLanguage(): String {
        val code = LocaleController.getInstance().getCurrentLocale().language
        return if (code.isNullOrEmpty()) "en" else code
    }

    private fun autoValue(): CharSequence? {
        return when {
            recognitionLanguage == "none" -> getString(R.string.RecognitionChoose)
            recognitionLanguage == systemLanguage() -> "\u2713"
            else -> null
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(uButton(
            TrItem.INFO_DICTATION,
            getString(R.string.Dictation),
            subtext = getString(R.string.DictationInfo)
        ))
        items.add(uButton(
            TrItem.INFO_PRIVACY,
            getString(R.string.SpeechPrivacy),
            subtext = getString(R.string.AudioTranscriptionPrivacy)
        ))

        items.add(uCheck(
            TrItem.LIVE_TRANSCRIBE,
            getString(R.string.TranscribeWhileRecording),
            liveTranscribeVoice,
            icon = R.drawable.msg_filled_reply_voice,
            linkAlias = "transcribeWhileRecording"
        ))
        items.add(UItem.asShadow(getString(R.string.TranscribeWhileRecordingInfo)))

        items.add(uCheck(
            TrItem.AUTO_TRANSCRIBE,
            getString(R.string.AutoTranscribeVoice),
            autoTranscribeVoice,
            linkAlias = "autoTranscribeVoice"
        ))
        items.add(UItem.asShadow(getString(R.string.AutoTranscribeVoiceInfo)))

        items.add(UItem.asHeader(getString(R.string.RecognitionLanguage)))

        items.add(uButton(
            TrItem.LANG_AUTO,
            getString(R.string.RecognitionAuto),
            value = autoValue(),
            linkAlias = "recognitionAuto"
        ))
        items.add(uButton(TrItem.LANG_RU, RecognitionModelDialogs.getRecognitionLanguageOption("ru"), value = languageValue("ru")))
        items.add(uButton(TrItem.LANG_UK, RecognitionModelDialogs.getRecognitionLanguageOption("uk"), value = languageValue("uk")))
        items.add(uButton(TrItem.LANG_EN, RecognitionModelDialogs.getRecognitionLanguageOption("en"), value = languageValue("en")))
        items.add(uButton(TrItem.LANG_FR, RecognitionModelDialogs.getRecognitionLanguageOption("fr"), value = languageValue("fr")))

        items.add(UItem.asShadow(getString(R.string.RecognitionInfo)))

        if (downloadedModels.isNotEmpty()) {
            items.add(uButton(
                TrItem.DELETE_MODELS,
                getString(R.string.DeleteRecognitionModel),
                icon = R.drawable.msg_delete,
                red = true,
                linkAlias = "deleteRecognitionModel"
            ))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val clicked = TrItem.entries.getOrNull(item.id - 1) ?: return
        when (clicked) {
            TrItem.INFO_DICTATION, TrItem.INFO_PRIVACY -> Unit
            TrItem.LIVE_TRANSCRIBE -> toggleBooleanSettingAndRefresh(item) { liveTranscribeVoice = it }
            TrItem.AUTO_TRANSCRIBE -> toggleBooleanSettingAndRefresh(item) { autoTranscribeVoice = it }
            TrItem.LANG_AUTO -> selectLanguage(systemLanguage())
            TrItem.LANG_RU -> selectLanguage("ru")
            TrItem.LANG_UK -> selectLanguage("uk")
            TrItem.LANG_EN -> selectLanguage("en")
            TrItem.LANG_FR -> selectLanguage("fr")
            TrItem.DELETE_MODELS -> RecognitionModelDialogs.showDeleteFlow(this, downloadedModels) { model ->
                if (recognitionLanguage == model.language) {
                    recognitionLanguage = "none"
                }
                listView.adapter?.update(true)
            }
        }
    }

    private fun selectLanguage(language: String) {
        val model = VoiceRecognitionController.getInstance()
            .listAvailableModels("vosk")
            .firstOrNull { it.language == language } ?: return

        val onReady = Runnable {
            recognitionLanguage = language
            listView.adapter?.update(true)
        }

        if (!isDownloaded(language)) {
            RecognitionModelDialogs.showDownloadDialog(this, language, model, onReady)
        } else {
            onReady.run()
        }
    }
}
