package com.techno.settings;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * Fake values shown in this app only: the larped Android version and the mocked About phone rows
 * (model, manufacturer, build number, kernel, baseband, security patch). Other apps and the system never see them.
 */
final class Larp {
    private Larp() { }

    static final String[] VERSIONS = {"4.0", "4.1", "4.2", "4.3", "4.4"};
    private static final String PREFS = "larp", KEY_ON = "enabled", KEY_VERSION = "version", KEY_SEARCH = "search_button";

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    // ---------- Android version ----------
    static boolean enabled(Context c) { return sp(c).getBoolean(KEY_ON, false); }

    /** The saved version, or 4.4 if none was chosen yet. */
    static String version(Context c) { return sp(c).getString(KEY_VERSION, VERSIONS[VERSIONS.length - 1]); }

    static void set(Context c, boolean on, String version) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean(KEY_ON, on);
        if (version != null) e.putString(KEY_VERSION, version);
        e.apply();
    }

    /** What to show as the Android version. */
    static String androidVersion(Context c) { return enabled(c) ? version(c) : Build.VERSION.RELEASE; }

    // ---------- "You are now a developer" (7 taps on Build number) ----------
    static boolean devUnlocked(Context c) { return sp(c).getBoolean("dev_unlocked", false); }

    static void setDevUnlocked(Context c, boolean on) { sp(c).edit().putBoolean("dev_unlocked", on).apply(); }

    // ---------- search button ----------
    static boolean searchEnabled(Context c) { return sp(c).getBoolean(KEY_SEARCH, false); }

    static void setSearch(Context c, boolean on) { sp(c).edit().putBoolean(KEY_SEARCH, on).apply(); }

    // ---------- Android 4.4 Settings theme ----------
    // Off (default) = Android 4.3 look: 4.3 app icon and menu icons, and no Home / Printing rows (4.4 additions).
    // On = Android 4.4 look: 4.4 app icon, 4.4 menu icons and the 4.4 header list.
    private static final String KEY_KITKAT = "kitkat_theme";

    static boolean kitkat(Context c) { return sp(c).getBoolean(KEY_KITKAT, false); }

    static void setKitkat(Context c, boolean on) {
        sp(c).edit().putBoolean(KEY_KITKAT, on).apply();
        applyLauncherIcon(c, on);
    }

    /** The launcher icon is switched by enabling one of two activity-aliases (Launcher43 / Launcher44). */
    static void applyLauncherIcon(Context c, boolean kitkat) {
        PackageManager pm = c.getPackageManager();
        ComponentName a43 = new ComponentName(c, "com.techno.settings.Launcher43");
        ComponentName a44 = new ComponentName(c, "com.techno.settings.Launcher44");
        // enable the new one first so there is always a launcher entry
        pm.setComponentEnabledSetting(kitkat ? a44 : a43, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        pm.setComponentEnabledSetting(kitkat ? a43 : a44, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    /** Call before super.onCreate() in every activity: 4.3 = translucent Holo action bar, 4.4 = solid one. */
    static void applyTheme(Activity a) {
        a.setTheme(kitkat(a) ? R.style.Theme_Settings44 : R.style.Theme_Settings43);
    }

    /** The action bar shows the launcher icon: the 4.3 sliders, or the 4.4 gear. */
    static int actionBarIcon(Context c) { return kitkat(c) ? R.mipmap.ic_launcher_44 : R.mipmap.ic_launcher; }

    /** Header titles that only exist in the Android 4.4 list. */
    static final String[] KITKAT_ONLY_TITLES = {"Home", "Printing"};

    // ---------- mocked text values ----------
    // The "model" keys keep the names used by the first version so an already saved model still works.
    private static String onKey(String k) { return k.equals("model") ? "mock_enabled" : "mock_" + k + "_on"; }
    private static String textKey(String k) { return k.equals("model") ? "mock_model" : "mock_" + k + "_text"; }

    static boolean mockOn(Context c, String key) { return sp(c).getBoolean(onKey(key), false); }

    /** The text the user typed, or "" if none yet. */
    static String mockText(Context c, String key) { return sp(c).getString(textKey(key), ""); }

    static void setMock(Context c, String key, boolean on, String text) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean(onKey(key), on);
        if (text != null) e.putString(textKey(key), text);
        e.apply();
    }

    /** The mocked text if that mock is on and has text, otherwise the real value. */
    static String mocked(Context c, String key, String real) {
        String m = mockText(c, key).trim();
        return mockOn(c, key) && m.length() > 0 ? m : real;
    }

    static String phoneModel(Context c) { return mocked(c, "model", Build.MODEL); }

    /** Turns off every larp and mock and forgets the typed values. The Search button and Android 4.4 theme settings are kept. */
    static void resetAll(Context c) {
        boolean search = searchEnabled(c), kk = kitkat(c), dev = devUnlocked(c);
        sp(c).edit().clear().putBoolean(KEY_SEARCH, search).putBoolean(KEY_KITKAT, kk).putBoolean("dev_unlocked", dev).apply();
    }
}
