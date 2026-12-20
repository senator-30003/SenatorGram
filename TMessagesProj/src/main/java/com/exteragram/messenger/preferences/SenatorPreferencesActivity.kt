/*

 This is the source code of senatorGram for Android.

 Based on exteraGram, licensed under the GNU GPL v. 3 or later,
 with the additional terms in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.exteragram.messenger.*
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/**
 * senatorGram: собственные настройки форка.
 *
 * Отдельный пункт «Настройки senatorGram» в главных настройках Telegram;
 * настройки exteraGram остались в «Настройки exteraGram».
 */
class SenatorPreferencesActivity : BasePreferencesActivity() {

    enum class SenatorItem {
        LOCAL_PREMIUM,
        AUTO_TRANSCRIBE,
        TRANSCRIPTION,
        FLAME_STREAK,
        DEVICE_MODEL;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.SenatorPreferences)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(uCheck(SenatorItem.LOCAL_PREMIUM, getString(R.string.LocalPremium), localPremium, icon = R.drawable.settings_premium, linkAlias = "localPremium"))
        items.add(UItem.asShadow(getString(R.string.LocalPremiumInfo)))
        items.add(uCheck(SenatorItem.AUTO_TRANSCRIBE, getString(R.string.AutoTranscribeVoice), autoTranscribeVoice, icon = R.drawable.msg_filled_reply_voice, linkAlias = "autoTranscribeVoice"))
        items.add(UItem.asShadow(getString(R.string.AutoTranscribeVoiceInfo)))
        items.add(uButton(SenatorItem.TRANSCRIPTION, getString(R.string.AudioTranscription), icon = R.drawable.msg_filled_reply_voice, linkAlias = "audioTranscription"))
        items.add(uCheck(SenatorItem.FLAME_STREAK, getString(R.string.FlameStreak), showFlameStreak, icon = R.drawable.senator_flame, linkAlias = "flameStreak"))
        items.add(UItem.asShadow(getString(R.string.FlameStreakInfo)))
        items.add(uButton(SenatorItem.DEVICE_MODEL, getString(R.string.DeviceName), value = deviceNameValue, icon = R.drawable.menu_devices, linkAlias = "deviceName"))
        items.add(UItem.asShadow(getString(R.string.DeviceNameInfo)))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val clickedItem = SenatorItem.entries.getOrNull(item.id - 1) ?: return
        when (clickedItem) {
            SenatorItem.LOCAL_PREMIUM -> toggleBooleanSettingAndRefresh(item) { localPremium = it }
            SenatorItem.AUTO_TRANSCRIBE -> toggleBooleanSettingAndRefresh(item) { autoTranscribeVoice = it }
            SenatorItem.TRANSCRIPTION -> presentFragment(TranscriptionPreferencesActivity())
            SenatorItem.FLAME_STREAK -> toggleBooleanSettingAndRefresh(item) { showFlameStreak = it }
            SenatorItem.DEVICE_MODEL -> showDeviceNameDialog()
        }
    }

    private val deviceNameValue: String
        get() = customDeviceModel.ifEmpty { Build.MANUFACTURER + " " + Build.MODEL }

    private fun showDeviceNameDialog() {
        val ctx = context ?: return
        val editText = EditTextBoldCursor(ctx).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(customDeviceModel)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.DeviceNameHint))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            background = null
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                24f, 0f, 24f, 10f
            ))
        }

        val builder = AlertDialog.Builder(ctx, resourceProvider).apply {
            setTitle(getString(R.string.DeviceName))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { dialogInterface, _ ->
                customDeviceModel = editText.text?.toString()?.trim() ?: ""
                listView.adapter.update(true)
                dialogInterface.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }
        }

        val dialog = builder.create().apply {
            setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
            setOnShowListener {
                editText.requestFocus()
                editText.setSelection(editText.length())
                AndroidUtilities.showKeyboard(editText)
            }
            setDismissDialogByButtons(false)
        }
        showDialog(dialog)
    }
}
