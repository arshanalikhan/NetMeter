package com.netmeter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    static final int BG = 0xFF0E1116, CARD = 0xFF151A21, BORDER = 0xFF222833, INNER = 0xFF1B2029,
            TEXT = 0xFFE8ECF2, MUTED = 0xFF8F99A8, MOB = 0xFFFFA94D, WIFI = 0xFF4C8DFF, WIFI_T = 0xFF7FB2FF;

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView downV, upV, liveLabel;
    private Card[] cards;
    private int tick;

    class Card {
        TextView range, total, unit, mob, wifi, avg;
        boolean compact;
        View mobBar, wifiBar;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        Db.get(this).importLegacyIfNeeded();
        SpeedService.start(this);

        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception ignored) {}
        }

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = col(dp(14));
        root.setPadding(dp(16), dp(20), dp(16), dp(28));
        sv.addView(root);

        // Header
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Net Meter", 22, TEXT, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView exp = text("\u2913", 20, 0xFFB7C0CD, false);
        exp.setGravity(Gravity.CENTER);
        exp.setContentDescription("Export CSV");
        exp.setBackground(box(CARD, 12, 0xFF262C36));
        exp.setOnClickListener(v -> exportCsv());
        head.addView(exp, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(head);

        // Live card
        LinearLayout live = col(dp(12));
        live.setPadding(dp(18), dp(18), dp(18), dp(18));
        live.setBackground(box(CARD, 20, BORDER));
        liveLabel = text("LIVE SPEED", 12, MUTED, true);
        liveLabel.setLetterSpacing(0.08f);
        live.addView(liveLabel);
        LinearLayout lr = row();
        downV = text("0", 32, TEXT, true);
        upV = text("0", 32, TEXT, true);
        lr.addView(speedCol("\u2193  Download", WIFI_T, downV), new LinearLayout.LayoutParams(0, -2, 1));
        lr.addView(speedCol("\u2191  Upload", MOB, upV), new LinearLayout.LayoutParams(0, -2, 1));
        live.addView(lr);
        root.addView(live);

        // Legend
        LinearLayout leg = row();
        leg.setPadding(dp(6), 0, 0, 0);
        leg.addView(legend("Mobile", MOB));
        View sp = new View(this); leg.addView(sp, new LinearLayout.LayoutParams(dp(18), 1));
        leg.addView(legend("Wi-Fi", WIFI));
        root.addView(leg);

        String[] names = {"Today", "Yesterday", "This month", "Last 30 days", "Lifetime"};
        cards = new Card[names.length];
        for (int i = 0; i < names.length; i++) cards[i] = new Card();
        for (int i = 0; i < 4; i += 2) {
            LinearLayout pair = row();
            LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -1, 1); a.rightMargin = dp(6);
            LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, -1, 1); b2.leftMargin = dp(6);
            pair.addView(card(names[i], cards[i], true), a);
            pair.addView(card(names[i + 1], cards[i + 1], true), b2);
            root.addView(pair);
        }
        root.addView(card(names[4], cards[4], false));

        setContentView(sv);
    }

    @Override protected void onResume() { super.onResume(); refreshTotals(); h.post(loop); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(loop); }

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            setSpeed(downV, SpeedService.liveDown);
            setSpeed(upV, SpeedService.liveUp);
            liveLabel.setText(SpeedService.liveWifi ? "LIVE SPEED · WI-FI" : "LIVE SPEED · MOBILE");
            if (++tick % 3 == 0) refreshTotals();
            h.postDelayed(this, 1000);
        }
    };

    private void setSpeed(TextView t, double bps) {
        String[] p = Fmt.iconParts(bps);
        t.setText(new android.text.SpannableStringBuilder(p[0]).append(small(" " + p[1])));
    }

    private CharSequence small(String s) {
        android.text.SpannableString ss = new android.text.SpannableString(s);
        ss.setSpan(new android.text.style.RelativeSizeSpan(0.45f), 0, s.length(), 0);
        ss.setSpan(new android.text.style.ForegroundColorSpan(MUTED), 0, s.length(), 0);
        return ss;
    }

    private void refreshTotals() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat d = new SimpleDateFormat("MMM d", Locale.US);
        Calendar c = Calendar.getInstance();
        String today = f.format(c.getTime()), todayL = d.format(c.getTime());
        c.add(Calendar.DAY_OF_YEAR, -1);
        String yest = f.format(c.getTime()), yestL = d.format(c.getTime());
        c = Calendar.getInstance(); c.set(Calendar.DAY_OF_MONTH, 1);
        String month = f.format(c.getTime()), monthL = d.format(c.getTime());
        c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -29);
        String d30 = f.format(c.getTime()), d30L = d.format(c.getTime());
        Db db = Db.get(this);
        String first = db.firstDate();
        String lifeL = "All time";
        try { if (first != null) lifeL = "Since " + new SimpleDateFormat("MMM yyyy", Locale.US).format(f.parse(first)); } catch (Exception ignored) {}

        double pm = SpeedService.pendingMob, pw = SpeedService.pendingWifi; // not yet flushed, belongs to today
        double[][] v = {
                db.sumSince(today), db.sumRange(yest, yest), db.sumSince(month), db.sumSince(d30), db.sumSince("0000")
        };
        String[] r = {todayL, yestL, monthL + " – " + todayL, d30L + " – " + todayL, lifeL};
        for (int i = 0; i < cards.length; i++) {
            double m = v[i][0] + (i == 1 ? 0 : pm), w = v[i][1] + (i == 1 ? 0 : pw);
            fill(cards[i], r[i], m, w);
            if (i >= 2) {
                int days = i == 2 ? Calendar.getInstance().get(Calendar.DAY_OF_MONTH) : i == 3 ? 30 : lifeDays(first, f);
                days = Math.max(1, days);
                cards[i].avg.setText(i == 4
                        ? "Avg per day  " + Fmt.mb((m + w) / days) + "   ·   Mobile " + Fmt.mb(m / days) + "   ·   Wi-Fi " + Fmt.mb(w / days)
                        : "Avg " + Fmt.mb((m + w) / days) + " / day");
                cards[i].avg.setVisibility(View.VISIBLE);
            }
        }
    }

    private int lifeDays(String first, SimpleDateFormat f) {
        try { return (int) ((System.currentTimeMillis() - f.parse(first).getTime()) / 86400000L) + 1; }
        catch (Exception e) { return 1; }
    }

    private void fill(Card k, String range, double m, double w) {
        k.range.setText(range);
        String[] t = split(m + w);
        k.total.setText(t[0]);
        k.unit.setText(k.compact ? t[1] : t[1] + " total");
        k.mob.setText(Fmt.mb(m));
        k.wifi.setText(Fmt.mb(w));
        double tot = m + w;
        float mp = tot > 0 ? (float) (m / tot) : 0, wp = tot > 0 ? 1 - mp : 0;
        if (m > 0 && mp < 0.015f) { mp = 0.015f; wp = 0.985f; }
        ((LinearLayout.LayoutParams) k.mobBar.getLayoutParams()).weight = mp;
        ((LinearLayout.LayoutParams) k.wifiBar.getLayoutParams()).weight = wp;
        k.mobBar.requestLayout();
    }

    private static String[] split(double mb) {
        if (mb < 1) return new String[]{String.format(Locale.US, "%.0f", mb * 1024), "KB"};
        if (mb < 1024) return new String[]{String.format(Locale.US, "%.1f", mb), "MB"};
        if (mb < 1048576) return new String[]{String.format(Locale.US, "%.2f", mb / 1024), "GB"};
        return new String[]{String.format(Locale.US, "%.2f", mb / 1048576), "TB"};
    }

    private View card(String name, Card k, boolean compact) {
        k.compact = compact;
        LinearLayout c = col(dp(compact ? 10 : 12));
        int pd = compact ? 14 : 18;
        c.setPadding(dp(pd), dp(16), dp(pd), dp(16));
        c.setBackground(box(CARD, 20, BORDER));

        if (compact) {
            LinearLayout top = col(dp(2));
            top.addView(text(name, 15, TEXT, true));
            top.addView(k.range = text("", 12, MUTED, false));
            c.addView(top);
        } else {
            LinearLayout top = row();
            top.setGravity(Gravity.BOTTOM);
            top.addView(text(name, 15, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
            top.addView(k.range = text("", 12, MUTED, false));
            c.addView(top);
        }

        LinearLayout tl = row();
        tl.setGravity(Gravity.BOTTOM);
        tl.addView(k.total = text("0", compact ? 26 : 32, TEXT, true));
        k.unit = text("", 14, MUTED, false);
        k.unit.setPadding(dp(5), 0, 0, dp(compact ? 4 : 5));
        tl.addView(k.unit);
        c.addView(tl);
        k.avg = text("", compact ? 12 : 13, MUTED, false);
        k.avg.setVisibility(View.GONE);
        c.addView(k.avg);

        LinearLayout bar = row();
        GradientDrawable bb = box(BORDER, 4, 0); bar.setBackground(bb);
        bar.setClipToOutline(true);
        k.mobBar = new View(this); k.mobBar.setBackgroundColor(MOB);
        k.wifiBar = new View(this); k.wifiBar.setBackgroundColor(WIFI);
        bar.addView(k.mobBar, new LinearLayout.LayoutParams(0, -1, 0));
        bar.addView(k.wifiBar, new LinearLayout.LayoutParams(0, -1, 1));
        c.addView(bar, new LinearLayout.LayoutParams(-1, dp(8)));

        k.mob = text("", compact ? 15 : 18, TEXT, true);
        k.wifi = text("", compact ? 15 : 18, TEXT, true);
        if (compact) {
            LinearLayout two = col(dp(8));
            two.addView(stat("Mobile", MOB, k.mob, true));
            two.addView(stat("Wi-Fi", WIFI_T, k.wifi, true));
            c.addView(two);
        } else {
            LinearLayout two = row();
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, -2, 1);
            lp1.rightMargin = dp(5);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, -2, 1);
            lp2.leftMargin = dp(5);
            two.addView(stat("Mobile", MOB, k.mob, false), lp1);
            two.addView(stat("Wi-Fi", WIFI_T, k.wifi, false), lp2);
            c.addView(two);
        }
        return c;
    }

    private View stat(String label, int color, TextView value, boolean compact) {
        LinearLayout s = col(dp(2));
        s.setPadding(dp(compact ? 10 : 12), dp(compact ? 8 : 10), dp(compact ? 10 : 12), dp(compact ? 8 : 10));
        s.setBackground(box(INNER, 12, 0));
        s.addView(text(label, 12, color, true));
        s.addView(value);
        return s;
    }

    private View speedCol(String label, int color, TextView value) {
        LinearLayout s = col(dp(2));
        s.addView(text(label, 13, color, false));
        s.addView(value);
        return s;
    }

    private View legend(String label, int color) {
        LinearLayout l = row();
        l.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this); dot.setBackground(box(color, 3, 0));
        l.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        TextView t = text(label, 13, 0xFFB7C0CD, false);
        t.setPadding(dp(6), 0, 0, 0);
        l.addView(t);
        return l;
    }

    private void exportCsv() {
        try {
            File f = new File(getExternalFilesDir(null), "net_usage.csv");
            try (FileWriter w = new FileWriter(f)) {
                w.write("date,mobile_MB,wifi_MB,total_MB\n");
                for (Db.Row r : Db.get(this).all())
                    w.write(String.format(Locale.US, "%s,%.3f,%.3f,%.3f\n", r.date, r.mobile, r.wifi, r.mobile + r.wifi));
            }
            Toast.makeText(this, "Saved: " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout col(int gap) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setSize(1, gap);
        l.setDividerDrawable(d); l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        return l;
    }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }
    private GradientDrawable box(int fill, int r, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(r));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
