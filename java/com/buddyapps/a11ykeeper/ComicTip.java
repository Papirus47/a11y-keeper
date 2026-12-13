package com.buddyapps.a11ykeeper;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * Подсказка-облачко в стиле комикса: пузырь с хвостиком, текст виден целиком
 * (фикс обрезания из 1.56). Тап по облачку закрывает его НАВСЕГДА; посмотреть
 * подсказки повторно можно только в FAQ и в Настройках (нижняя строка).
 */
final class ComicTip {

    private ComicTip() {
    }

    /** Показывает облако, если подсказку с этим id ещё не закрывали тапом навсегда. */
    static void maybe(Activity a, View anchor, String id, String text) {
        if (Keeper.tipSeen(a, id)) {
            return;
        }
        show(a, anchor, text, id);
    }

    /** Повторный показ из FAQ/Настроек: закрытие ничего не запоминает. */
    static void again(Activity a, View anchor, String text) {
        show(a, anchor, text, null);
    }

    private static void show(final Activity a, View anchor, String text, final String id) {
        if (a == null || a.isFinishing() || a.isDestroyed() || anchor == null) {
            return;
        }
        final TextView bubble = new TextView(a);
        bubble.setText(text);
        bubble.setTextSize(13);
        bubble.setTextColor(0xFF1B1B1F);
        bubble.setLineSpacing(dp(a, 2), 1f);
        int pad = dp(a, 12);
        bubble.setPadding(pad, pad, pad, pad + dp(a, 10));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(0xFFFFFFFF);
        panel.setCornerRadius(dp(a, 14));
        panel.setStroke(dp(a, 2), 0xFF1B1B1F);
        bubble.setBackground(panel);

        int screenW = a.getResources().getDisplayMetrics().widthPixels;
        int maxW = screenW - dp(a, 32);
        bubble.setMaxWidth(maxW);
        int widthSpec = View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        bubble.measure(widthSpec, heightSpec);

        final PopupWindow pw = new PopupWindow(bubble,
                Math.min(bubble.getMeasuredWidth() + dp(a, 8), maxW),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pw.setOutsideTouchable(true);
        pw.setBackgroundDrawable(new GradientDrawable());
        pw.setTouchable(true);
        bubble.setOnClickListener(v -> {
            if (id != null) {
                // Тап по облачку = закрыть навсегда.
                Keeper.markTipSeen(a, id);
            }
            pw.dismiss();
        });
        // Показываем над элементом, хвостик «изо рта» смотрит вниз.
        int y = -bubble.getMeasuredHeight() - anchor.getHeight() - dp(a, 10);
        try {
            pw.showAsDropDown(anchor, 0, y);
        } catch (Throwable t) {
            try {
                pw.showAtLocation(a.getWindow().getDecorView(), Gravity.CENTER, 0, 0);
            } catch (Throwable ignored) {
            }
        }
    }

    private static int dp(Activity a, int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }
}
