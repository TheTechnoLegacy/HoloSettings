package com.techno.settings;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.widget.RemoteViews;

/**
 * "Power control" home-screen widget, laid out like AOSP 4.4's: Wi-Fi, Bluetooth, Location, Sync, Brightness.
 * Wi-Fi, Bluetooth, Sync and Brightness toggle for real. Location can only be changed by the system, so that button
 * shows the state and opens the system Location screen. Brightness needs "Modify system settings" (the button asks).
 */
public class PowerWidget extends AppWidgetProvider {
    static final String ACTION_TOGGLE = "com.techno.settings.widget.TOGGLE";
    private static final String EXTRA_BUTTON = "button";

    // Brightness cycle like AOSP: AUTO -> MIN -> DEFAULT -> MAX -> AUTO
    private static final int BRIGHT_MIN = 10, BRIGHT_DEFAULT = 102, BRIGHT_MAX = 255;
    private static final float FULL_THRESHOLD = 0.8f, HALF_THRESHOLD = 0.3f;

    // indicator drawables: {left, center, right} for off / mid / on
    private static final int[] IND_OFF = {R.drawable.appwidget_settings_ind_off_l_holo, R.drawable.appwidget_settings_ind_off_c_holo, R.drawable.appwidget_settings_ind_off_r_holo};
    private static final int[] IND_MID = {R.drawable.appwidget_settings_ind_mid_l_holo, R.drawable.appwidget_settings_ind_mid_c_holo, R.drawable.appwidget_settings_ind_mid_r_holo};
    private static final int[] IND_ON = {R.drawable.appwidget_settings_ind_on_l_holo, R.drawable.appwidget_settings_ind_on_c_holo, R.drawable.appwidget_settings_ind_on_r_holo};
    private static final int L = 0, C = 1, R_ = 2;

    @Override public void onUpdate(Context c, AppWidgetManager awm, int[] ids) {
        try { awm.updateAppWidget(ids, build(c)); } catch (Throwable t) { App.log(c, "widget onUpdate", t); }
    }

    @Override public void onReceive(Context c, Intent i) {
        try { super.onReceive(c, i); } catch (Throwable t) { App.log(c, "widget onReceive", t); } // normal widget actions
        String a = i.getAction();
        if (ACTION_TOGGLE.equals(a)) {
            try { toggle(c, i.getStringExtra(EXTRA_BUTTON)); } catch (Throwable t) { App.log(c, "widget toggle", t); }
            updateAll(c);
        } else if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(a) || BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)
                || "android.location.MODE_CHANGED".equals(a) || "android.location.PROVIDERS_CHANGED".equals(a)
                || "com.android.sync.SYNC_CONN_STATUS_CHANGED".equals(a)) {
            updateAll(c);
        }
    }

    /** Redraws every placed widget (also called from the app so a newly granted permission shows up). */
    static void updateAll(Context c) {
        AppWidgetManager awm = AppWidgetManager.getInstance(c);
        int[] ids = awm.getAppWidgetIds(new ComponentName(c, PowerWidget.class));
        try { if (ids != null && ids.length > 0) awm.updateAppWidget(ids, build(c)); }
        catch (Throwable t) { App.log(c, "widget updateAll", t); }
    }

    // ---------- state ----------
    private static int wifiState(Context c) {
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wm.getWifiState();
    }

    private static int btState() {
        try {
            BluetoothAdapter b = BluetoothAdapter.getDefaultAdapter();
            return b == null ? BluetoothAdapter.STATE_OFF : b.getState();
        } catch (SecurityException e) { return BluetoothAdapter.STATE_OFF; }
    }

    private static int locationMode(Context c) {
        try { return Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.LOCATION_MODE); }
        catch (Exception e) { return 0; }
    }

    private static boolean syncOn() {
        try { return ContentResolver.getMasterSyncAutomatically(); } catch (SecurityException e) { return false; }
    }

    private static int brightness(Context c) {
        try { return Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS); } catch (Exception e) { return 0; }
    }

    private static boolean autoBrightness(Context c) {
        try {
            return Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE)
                    == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
        } catch (Exception e) { return false; }
    }

    // ---------- drawing ----------
    /** Each button is drawn on its own, so one failing feature can't leave the whole widget blank. Problems go to crash.log. */
    private static RemoteViews build(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.power_widget);
        try { drawWifi(c, v); } catch (Throwable t) { App.log(c, "widget wifi", t); }
        try { drawBluetooth(c, v); } catch (Throwable t) { App.log(c, "widget bluetooth", t); }
        try { drawLocation(c, v); } catch (Throwable t) { App.log(c, "widget location", t); }
        try { drawSync(c, v); } catch (Throwable t) { App.log(c, "widget sync", t); }
        try { drawBrightness(c, v); } catch (Throwable t) { App.log(c, "widget brightness", t); }
        try { drawClicks(c, v); } catch (Throwable t) { App.log(c, "widget clicks", t); }
        return v;
    }

    private static void drawWifi(Context c, RemoteViews v) {
        int w = wifiState(c);
        boolean on = w == WifiManager.WIFI_STATE_ENABLED, mid = w == WifiManager.WIFI_STATE_ENABLING || w == WifiManager.WIFI_STATE_DISABLING;
        v.setImageViewResource(R.id.img_wifi, on || w == WifiManager.WIFI_STATE_ENABLING ? R.drawable.ic_appwidget_settings_wifi_on_holo : R.drawable.ic_appwidget_settings_wifi_off_holo);
        v.setImageViewResource(R.id.ind_wifi, (mid ? IND_MID : on ? IND_ON : IND_OFF)[L]);
        v.setContentDescription(R.id.btn_wifi, "Wi-Fi " + (on ? "on" : mid ? "changing" : "off"));
    }

    private static void drawBluetooth(Context c, RemoteViews v) {
        int b = btState();
        boolean on = b == BluetoothAdapter.STATE_ON, mid = b == BluetoothAdapter.STATE_TURNING_ON || b == BluetoothAdapter.STATE_TURNING_OFF;
        v.setImageViewResource(R.id.img_bluetooth, on || b == BluetoothAdapter.STATE_TURNING_ON ? R.drawable.ic_appwidget_settings_bluetooth_on_holo : R.drawable.ic_appwidget_settings_bluetooth_off_holo);
        v.setImageViewResource(R.id.ind_bluetooth, (mid ? IND_MID : on ? IND_ON : IND_OFF)[C]);
        v.setContentDescription(R.id.btn_bluetooth, "Bluetooth " + (on ? "on" : mid ? "changing" : "off"));
    }

    private static void drawLocation(Context c, RemoteViews v) {
        int loc = locationMode(c);
        boolean saving = loc == 2; // battery saving
        v.setImageViewResource(R.id.img_location, loc == 0 ? R.drawable.ic_appwidget_settings_location_off_holo
                : saving ? R.drawable.ic_appwidget_settings_location_saving_holo : R.drawable.ic_appwidget_settings_location_on_holo);
        v.setImageViewResource(R.id.ind_location, (loc == 0 ? IND_OFF : saving ? IND_MID : IND_ON)[C]);
        v.setContentDescription(R.id.btn_location, "Location " + (loc == 0 ? "off" : "on"));
    }

    private static void drawSync(Context c, RemoteViews v) {
        boolean s = syncOn();
        v.setImageViewResource(R.id.img_sync, s ? R.drawable.ic_appwidget_settings_sync_on_holo : R.drawable.ic_appwidget_settings_sync_off_holo);
        v.setImageViewResource(R.id.ind_sync, (s ? IND_ON : IND_OFF)[C]);
        v.setContentDescription(R.id.btn_sync, "Sync " + (s ? "on" : "off"));
    }

    private static void drawBrightness(Context c, RemoteViews v) {
        if (autoBrightness(c)) {
            v.setImageViewResource(R.id.img_brightness, R.drawable.ic_appwidget_settings_brightness_auto_holo);
            v.setImageViewResource(R.id.ind_brightness, IND_ON[R_]);
            v.setContentDescription(R.id.btn_brightness, "Brightness automatic");
        } else {
            int br = brightness(c);
            boolean full = br > BRIGHT_MAX * FULL_THRESHOLD, half = br > BRIGHT_MAX * HALF_THRESHOLD;
            v.setImageViewResource(R.id.img_brightness, full ? R.drawable.ic_appwidget_settings_brightness_full_holo
                    : half ? R.drawable.ic_appwidget_settings_brightness_half_holo : R.drawable.ic_appwidget_settings_brightness_off_holo);
            v.setImageViewResource(R.id.ind_brightness, (half ? IND_ON : IND_OFF)[R_]);
            v.setContentDescription(R.id.btn_brightness, "Brightness " + (full ? "full" : half ? "half" : "off"));
        }
    }

    private static void drawClicks(Context c, RemoteViews v) {
        v.setOnClickPendingIntent(R.id.btn_wifi, toggleIntent(c, "wifi", 1));
        v.setOnClickPendingIntent(R.id.btn_bluetooth, toggleIntent(c, "bluetooth", 2));
        v.setOnClickPendingIntent(R.id.btn_sync, toggleIntent(c, "sync", 4));
        v.setOnClickPendingIntent(R.id.btn_location, activity(c, 3, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        if (Settings.System.canWrite(c)) {
            v.setOnClickPendingIntent(R.id.btn_brightness, toggleIntent(c, "brightness", 5));
        } else { // no permission yet: the button opens the permission screen instead
            v.setOnClickPendingIntent(R.id.btn_brightness, activity(c, 5,
                    new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))));
        }
    }

    private static PendingIntent toggleIntent(Context c, String button, int code) {
        Intent i = new Intent(c, PowerWidget.class).setAction(ACTION_TOGGLE).putExtra(EXTRA_BUTTON, button);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent activity(Context c, int code, Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ---------- actions ----------
    private static void toggle(Context c, String button) {
        if (button == null) return;
        try {
            if (button.equals("wifi")) {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                int st = wm.getWifiState();
                wm.setWifiEnabled(!(st == WifiManager.WIFI_STATE_ENABLED || st == WifiManager.WIFI_STATE_ENABLING));
            } else if (button.equals("bluetooth")) {
                BluetoothAdapter b = BluetoothAdapter.getDefaultAdapter();
                if (b != null) {
                    int st = b.getState();
                    if (st == BluetoothAdapter.STATE_ON || st == BluetoothAdapter.STATE_TURNING_ON) b.disable(); else b.enable();
                }
            } else if (button.equals("sync")) {
                ContentResolver.setMasterSyncAutomatically(!syncOn());
            } else if (button.equals("brightness")) {
                cycleBrightness(c);
            }
        } catch (SecurityException ignored) { }
    }

    private static void cycleBrightness(Context c) {
        if (!Settings.System.canWrite(c)) return;
        ContentResolver cr = c.getContentResolver();
        int br = brightness(c);
        boolean auto = autoBrightness(c);
        int newBr = br;
        boolean newAuto = false;
        if (auto) newBr = BRIGHT_MIN;
        else if (br < BRIGHT_DEFAULT) newBr = BRIGHT_DEFAULT;
        else if (br < BRIGHT_MAX) newBr = BRIGHT_MAX;
        else newAuto = true; // back to automatic
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                newAuto ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        if (!newAuto) Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, newBr);
    }
}
