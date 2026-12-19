package com.exteragram.messenger.badges;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

/**
 * senatorGram: оранжевая плашка «DEV» рядом с ником разработчика.
 *
 * <p>Показывается только для аккаунта с username {@link #DEV_USERNAME}:
 * в списке чатов, шапке чата и профиле. В «Избранном» (свой dialogId в
 * списке/шапке) плашка не выводится, чтобы не попадать на «Saved Messages».</p>
 */
public final class DevBadgeController {

    public static final String DEV_USERNAME = "senator_30003";
    public static final int BADGE_COLOR = 0xFFFF6B35;
    public static final int BADGE_TEXT_COLOR = 0xFFFFFFFF;

    private static final String BADGE_TEXT = "DEV";
    private static final float TEXT_SIZE_RATIO = 0.56f;

    private DevBadgeController() {
    }

    /** Пользователь с dialogId — владелец DEV-аккаунта (в т.ч. свой профиль). */
    public static boolean isDevUser(int account, long dialogId) {
        if (dialogId <= 0) {
            return false;
        }
        TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
        if (user == null) {
            UserConfig userConfig = UserConfig.getInstance(account);
            if (userConfig != null && dialogId == userConfig.getClientUserId()) {
                user = userConfig.getCurrentUser();
            }
        }
        return UserObject.hasPublicUsername(user, DEV_USERNAME);
    }

    /** То же, но без «Избранного»: свой dialogId в списке чатов/шапке — это Saved Messages. */
    public static boolean canShowInChat(int account, long dialogId) {
        if (!isDevUser(account, dialogId)) {
            return false;
        }
        UserConfig userConfig = UserConfig.getInstance(account);
        return userConfig == null || dialogId != userConfig.getClientUserId();
    }

    /** Суффикс « [DEV]» (пробел + плашка). */
    public static CharSequence createSuffix() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(' ');
        int start = sb.length();
        sb.append(BADGE_TEXT);
        sb.setSpan(new DevBadgeSpan(), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** Ширина суффикса для резервирования места при обрезке ника. */
    public static int getSuffixWidth(Paint paint) {
        if (paint == null) {
            return 0;
        }
        return (int) Math.ceil(paint.measureText(" ")) + measureBadge(paint);
    }

    private static TextPaint badgeTextPaint(Paint base) {
        TextPaint tp = new TextPaint(base);
        tp.setTextSize(base.getTextSize() * TEXT_SIZE_RATIO);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setColor(BADGE_TEXT_COLOR);
        tp.setLetterSpacing(0.04f);
        return tp;
    }

    private static float horizontalPadding(Paint base) {
        return base.getTextSize() * TEXT_SIZE_RATIO * 0.55f;
    }

    private static int measureBadge(Paint base) {
        TextPaint tp = badgeTextPaint(base);
        float pad = horizontalPadding(base);
        return (int) Math.ceil(pad * 2f + tp.measureText(BADGE_TEXT));
    }

    private static final class DevBadgeSpan extends ReplacementSpan {

        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        DevBadgeSpan() {
            backgroundPaint.setColor(BADGE_COLOR);
            backgroundPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            return measureBadge(paint);
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            TextPaint tp = badgeTextPaint(paint);

            float pad = horizontalPadding(paint);
            float textWidth = tp.measureText(text, start, end);
            float width = pad * 2f + textWidth;

            Paint.FontMetrics fm = tp.getFontMetrics();
            float textHeight = fm.descent - fm.ascent;
            float pillHeight = textHeight * 1.36f;
            float centerY = (top + bottom) / 2f;
            float pillTop = centerY - pillHeight / 2f;
            float pillBottom = centerY + pillHeight / 2f;
            float radius = pillHeight / 2f;

            canvas.drawRoundRect(x, pillTop, x + width, pillBottom, radius, radius, backgroundPaint);

            float baseline = centerY - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(text, start, end, x + pad, baseline, tp);
        }
    }
}
