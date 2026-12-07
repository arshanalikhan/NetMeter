package com.netmeter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

public class SpeedService extends Service {
    static final String CH = "speed";
    static final int ID = 1;
    static volatile double liveDown, liveUp, pendingMob, pendingWifi;
    static volatile boolean liveWifi = true;
    private final Handler h = new Handler(Looper.getMainLooper());
    private long lastRx = -1, lastTx, lastMob, lastT;
    private double pendMob, pendWifi;
    private int tick;
    private Bitmap bmp;
    private Paint pBig, pSmall;
    private NotificationManager nm;

    public static void start(Context c) {
        c.startForegroundService(new Intent(c, SpeedService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CH, "Speed meter", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false); ch.setSound(null, null);
        nm.createNotificationChannel(ch);
        bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        pBig = new Paint(Paint.ANTI_ALIAS_FLAG); pBig.setColor(Color.WHITE);
        pBig.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); pBig.setTextAlign(Paint.Align.CENTER);
        pSmall = new Paint(pBig); pSmall.setTextSize(36);
        startForeground(ID, build(0, 0));
        Db.get(this).importLegacyIfNeeded();
        h.post(loop);
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onDestroy() { h.removeCallbacks(loop); flush(); super.onDestroy(); }

    private boolean onWifi() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return nc != null && !nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
    }

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            long rx = TrafficStats.getTotalRxBytes(), tx = TrafficStats.getTotalTxBytes();
            long mob = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes();
            double down = 0, up = 0;
            if (lastRx >= 0 && rx >= lastRx && tx >= lastTx) {
                double dt = Math.max(1, now - lastT) / 1000.0;
                long dTot = (rx - lastRx) + (tx - lastTx);
                long dMob = Math.max(0, Math.min(dTot, mob - lastMob));
                down = (rx - lastRx) / dt; up = (tx - lastTx) / dt;
                // Wi-Fi = everything not mobile (also covers hotspot/ethernet), loopback excluded by kernel counters.
                pendMob += dMob / 1048576.0;
                pendWifi += (dTot - dMob) / 1048576.0;
            }
            liveDown = down; liveUp = up; pendingMob = pendMob; pendingWifi = pendWifi; liveWifi = onWifi();
            lastRx = rx; lastTx = tx; lastMob = mob; lastT = now;
            if (++tick % 10 == 0) flush();
            nm.notify(ID, build(down, up));
            h.postDelayed(this, 1000);
        }
    };

    private void flush() {
        if (pendMob > 0 || pendWifi > 0) {
            Db.get(this).add(Db.today(), pendMob, pendWifi);
            pendMob = 0; pendWifi = 0;
        }
    }

    private Notification build(double down, double up) {
        String[] p = Fmt.iconParts(down + up);
        bmp.eraseColor(Color.TRANSPARENT);
        Canvas c = new Canvas(bmp);
        pBig.setTextSize(p[0].length() >= 4 ? 46 : 58);
        c.drawText(p[0], 48, 54, pBig);
        c.drawText(p[1], 48, 92, pSmall);

        String today = Db.today();
        double[] t = Db.get(this).sumSince(today);
        double mob = t[0] + pendMob, wifi = t[1] + pendWifi;

        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CH)
                .setSmallIcon(Icon.createWithBitmap(bmp))
                .setContentTitle("↓ " + Fmt.speed(down) + "   ↑ " + Fmt.speed(up))
                .setContentText("Today  Mobile: " + Fmt.mb(mob) + "   Wi-Fi: " + Fmt.mb(wifi))
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi).build();
    }
}
