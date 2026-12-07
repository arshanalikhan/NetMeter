package com.netmeter;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Daily usage store. Values are in MB (same unit as the old app). */
public class Db extends SQLiteOpenHelper {
    private static Db inst;
    public static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }
    private final Context ctx;
    private Db(Context c) { super(c, "usage.db", null, 1); ctx = c; }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE usage(date TEXT PRIMARY KEY, mobile REAL NOT NULL DEFAULT 0, wifi REAL NOT NULL DEFAULT 0)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {}

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public synchronized void add(String date, double mobileMb, double wifiMb) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("INSERT OR IGNORE INTO usage(date,mobile,wifi) VALUES(?,0,0)", new Object[]{date});
        db.execSQL("UPDATE usage SET mobile=mobile+?, wifi=wifi+? WHERE date=?", new Object[]{mobileMb, wifiMb, date});
    }

    public static class Row { public String date; public double mobile, wifi; }

    public synchronized List<Row> all() {
        List<Row> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT date,mobile,wifi FROM usage ORDER BY date DESC", null)) {
            while (c.moveToNext()) {
                Row r = new Row(); r.date = c.getString(0); r.mobile = c.getDouble(1); r.wifi = c.getDouble(2);
                out.add(r);
            }
        }
        return out;
    }

    /** Sum [mobile, wifi] for dates >= from (yyyy-MM-dd). */
    public synchronized double[] sumSince(String from) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT IFNULL(SUM(mobile),0),IFNULL(SUM(wifi),0) FROM usage WHERE date>=?", new String[]{from})) {
            c.moveToFirst();
            return new double[]{c.getDouble(0), c.getDouble(1)};
        }
    }

    /** Sum [mobile, wifi] for from <= date <= to. */
    public synchronized double[] sumRange(String from, String to) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT IFNULL(SUM(mobile),0),IFNULL(SUM(wifi),0) FROM usage WHERE date>=? AND date<=?", new String[]{from, to})) {
            c.moveToFirst();
            return new double[]{c.getDouble(0), c.getDouble(1)};
        }
    }

    public synchronized String firstDate() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT MIN(date) FROM usage", null)) {
            c.moveToFirst();
            return c.isNull(0) ? null : c.getString(0);
        }
    }

    /** One-time import of the history extracted from Internet Speed Meter Lite. */
    public synchronized int importLegacyIfNeeded() {
        if (ctx.getSharedPreferences("nm", 0).getBoolean("legacy_imported", false)) return -1;
        int n = 0;
        try (InputStream in = ctx.getAssets().open("usage_history.json")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int k;
            while ((k = in.read(buf)) > 0) bo.write(buf, 0, k);
            JSONArray arr = new JSONArray(bo.toString("UTF-8"));
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    ContentValues cv = new ContentValues();
                    cv.put("date", o.getString("date"));
                    cv.put("mobile", o.getDouble("mobile"));
                    cv.put("wifi", o.getDouble("wifi"));
                    db.insertWithOnConflict("usage", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                    n++;
                }
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
            ctx.getSharedPreferences("nm", 0).edit().putBoolean("legacy_imported", true).apply();
        } catch (Exception e) { return 0; }
        return n;
    }
}
