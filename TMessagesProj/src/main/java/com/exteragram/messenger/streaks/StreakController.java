package com.exteragram.messenger.streaks;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;

import androidx.core.content.ContextCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.ColoredImageSpan;

import java.util.TimeZone;

/**
 * senatorGram: «огонёк» рядом с ником, как стрик в TikTok.
 *
 * <p>Счётчик локальный: +1 за каждый день, в который в чат ушло исходящее
 * сообщение. Пропустил день — серия начинается заново с 1. Пока записи нет,
 * показывается 1 (значение по умолчанию). На серверы ничего не уходит.</p>
 */
public final class StreakController {

    public static final int FLAME_COLOR = 0xFFFF6B35;

    private static final String PREFS_NAME = "senator_streaks";

    private StreakController() {
    }

    public static boolean isEnabled() {
        return ExteraConfig.getShowFlameStreak();
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String key(int account, long dialogId) {
        return "s" + account + "_" + dialogId;
    }

    /**
     * Где огонёк показывать нельзя: «Избранное» (свой аккаунт) и каналы
     * (вещательные, не супергруппы). Архив отсекается отдельно в DialogCell.
     */
    public static boolean canShowFlame(int account, long dialogId) {
        if (!isEnabled() || dialogId == 0) {
            return false;
        }
        UserConfig userConfig = UserConfig.getInstance(account);
        if (userConfig != null && dialogId == userConfig.getClientUserId()) {
            return false;
        }
        if (dialogId < 0) {
            TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            if (chat != null && ChatObject.isChannel(chat) && !ChatObject.isMegagroup(chat)) {
                return false;
            }
        }
        return true;
    }

    /** Номер дня по локальному времени: полночь — граница суток. */
    private static long today() {
        long now = System.currentTimeMillis();
        return (now + TimeZone.getDefault().getOffset(now)) / 86400000L;
    }

    public static int getStreakCount(int account, long dialogId) {
        if (dialogId == 0) {
            return 1;
        }
        String raw = prefs().getString(key(account, dialogId), null);
        if (raw == null) {
            return 1;
        }
        try {
            int comma = raw.indexOf(',');
            if (comma <= 0) {
                return 1;
            }
            int count = Integer.parseInt(raw.substring(0, comma));
            long day = Long.parseLong(raw.substring(comma + 1));
            long today = today();
            if (count < 1 || day < today - 1) {
                return 1;
            }
            return count;
        } catch (Throwable ignore) {
            return 1;
        }
    }

    /** Вызвать при отправке исходящего сообщения в чат. */
    public static void onOutgoingMessage(int account, long dialogId) {
        if (!canShowFlame(account, dialogId)) {
            return;
        }
        long today = today();
        int count = 1;
        try {
            String raw = prefs().getString(key(account, dialogId), null);
            if (raw != null) {
                int comma = raw.indexOf(',');
                if (comma > 0) {
                    int stored = Integer.parseInt(raw.substring(0, comma));
                    long lastDay = Long.parseLong(raw.substring(comma + 1));
                    if (lastDay == today) {
                        count = Math.max(1, stored);
                    } else if (lastDay == today - 1) {
                        count = Math.max(1, stored) + 1;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        prefs().edit().putString(key(account, dialogId), count + "," + today).apply();
    }

    /**
     * Суффикс для ника: « 🔥 3» (пробел, иконка, пробел, число).
     * Иконка не перекрашивается цветом текста.
     */
    public static CharSequence createFlameSuffix(int account, long dialogId, int iconSizeDp) {
        int count = getStreakCount(account, dialogId);
        Drawable flame = ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.senator_flame);
        if (flame == null) {
            return "";
        }
        flame = flame.mutate();
        ColoredImageSpan iconSpan = new ColoredImageSpan(flame);
        iconSpan.recolorDrawable = false;
        iconSpan.setSize(AndroidUtilities.dp(iconSizeDp));

        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(' ');
        int iconStart = sb.length();
        sb.append('\u00A0');
        sb.setSpan(iconSpan, iconStart, iconStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int numStart = sb.length();
        sb.append(' ').append(String.valueOf(count));
        sb.setSpan(new ForegroundColorSpan(FLAME_COLOR), numStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** Ширина суффикса для зарезервированного места при обрезке ника. */
    public static int getFlameSuffixWidth(TextPaint paint, int account, long dialogId, int iconSizeDp) {
        int count = getStreakCount(account, dialogId);
        return (int) Math.ceil(paint.measureText(" ")) + AndroidUtilities.dp(iconSizeDp)
                + (int) Math.ceil(paint.measureText(" " + count));
    }
}
