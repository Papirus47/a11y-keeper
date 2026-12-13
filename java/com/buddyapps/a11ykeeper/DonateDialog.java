package com.buddyapps.a11ykeeper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Диалог «Поддержать на кофе»: крипта (USDT TRC-20, основной) и Boosty (опционально).
 * Ko-fi/PayPal/BuyMeACoffee не используются — выплаты в РФ не работают.
 * Кнопка донатов на экране скрыта, пока адрес не вписан в Настройках.
 */
final class DonateDialog {

    private DonateDialog() {
    }

    /** Есть ли что показывать: адрес крипты или ссылка Boosty. */
    static boolean hasAnything(Activity a) {
        return !Keeper.prefs(a).getString(Keeper.P_DONATE_USDT, "").trim().isEmpty()
                || !Keeper.prefs(a).getString(Keeper.P_DONATE_BOOSTY, "").trim().isEmpty();
    }

    static void show(final Activity a) {
        String usdt = Keeper.prefs(a).getString(Keeper.P_DONATE_USDT, "").trim();
        String boosty = Keeper.prefs(a).getString(Keeper.P_DONATE_BOOSTY, "").trim();

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(a, 20);
        box.setPadding(pad, dp(a, 10), pad, dp(a, 6));

        TextView intro = new TextView(a);
        intro.setText("Кружка с сердечком: если приложение сэкономило вам нервы — "
                + "можно угостить автора кофе.");
        intro.setTextSize(14);
        intro.setTextColor(0xFF1B1B1F);
        intro.setPadding(0, 0, 0, dp(a, 12));
        box.addView(intro);

        if (!usdt.isEmpty()) {
            TextView head = new TextView(a);
            head.setText("Крипта (основной способ)");
            head.setTextSize(12);
            head.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            head.setTextColor(0xFF5F6368);
            box.addView(head);

            TextView addr = new TextView(a);
            addr.setText("USDT TRC-20");
            addr.setTextSize(13);
            addr.setTextColor(0xFF1B1B1F);
            addr.setPadding(0, dp(a, 6), 0, dp(a, 2));
            box.addView(addr);

            final TextView addrView = new TextView(a);
            addrView.setText(usdt);
            addrView.setTextIsSelectable(true);
            addrView.setTypeface(Typeface.MONOSPACE);
            addrView.setTextSize(13);
            addrView.setTextColor(0xFF1B1B1F);
            addrView.setBackground(rounded(a, 0xFFF1F3F4, dp(a, 10), 0xFFDADCE0));
            addrView.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(a, 4);
            box.addView(addrView, alp);

            TextView copy = new TextView(a);
            copy.setText("Скопировать адрес");
            copy.setTextSize(14);
            copy.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            copy.setGravity(Gravity.CENTER);
            copy.setMinHeight(dp(a, 44));
            copy.setTextColor(0xFFFFFFFF);
            copy.setBackground(rounded(a, 0xFF0D84FF, dp(a, 12), 0));
            copy.setClickable(true);
            copy.setFocusable(true);
            copy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("usdt_trc20", usdt));
                android.widget.Toast.makeText(a, "Адрес скопирован",
                        android.widget.Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(a, 10);
            box.addView(copy, clp);
        }

        if (!boosty.isEmpty()) {
            TextView boostyBtn = new TextView(a);
            boostyBtn.setText("Boosty — подписка / разовый донат");
            boostyBtn.setTextSize(14);
            boostyBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            boostyBtn.setGravity(Gravity.CENTER);
            boostyBtn.setMinHeight(dp(a, 44));
            boostyBtn.setTextColor(0xFF0D84FF);
            boostyBtn.setBackground(rounded(a, 0xFFFFFFFF, dp(a, 12), 0xFF0D84FF));
            boostyBtn.setClickable(true);
            boostyBtn.setFocusable(true);
            boostyBtn.setOnClickListener(v -> {
                try {
                    a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(boosty)));
                } catch (Throwable t) {
                    android.widget.Toast.makeText(a, "Не получилось открыть ссылку",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(a, 10);
            box.addView(boostyBtn, blp);
        }

        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);

        new AlertDialog.Builder(a)
                .setTitle("Поддержать на кофе ☕")
                .setView(scroll)
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static GradientDrawable rounded(Activity a, int bg, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(radius);
        if (stroke != 0) {
            d.setStroke(Math.max(1, dp(a, 1)), stroke);
        }
        return d;
    }

    private static int dp(Activity a, int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }
}
