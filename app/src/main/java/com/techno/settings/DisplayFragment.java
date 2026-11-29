package com.techno.settings;

import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceScreen;
import android.preference.PreferenceFragment;
import android.provider.Settings;

/** Display page: AOSP 4.4 display_settings.xml order and titles. Writes need "Modify system settings". */
public class DisplayFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private static final String CAST = "android.settings.CAST_SETTINGS";

    private void rm(String key) {
        Preference p = findPreference(key);
        if (p != null) getPreferenceScreen().removePreference(p);
    }

    private boolean resolves(String action) {
        return getActivity().getPackageManager().resolveActivity(new Intent(action), PackageManager.MATCH_DEFAULT_ONLY) != null
                || getActivity().getPackageManager().resolveActivity(new Intent(action), 0) != null;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        addPreferencesFromResource(R.xml.display_settings);
        if (!resolves(Settings.ACTION_DREAM_SETTINGS)) rm("screensaver");
        if (!resolves(CAST)) rm("wifi_display");
        for (String k : new String[]{"screen_timeout", "accelerometer", "font_size"}) {
            Preference p = findPreference(k);
            if (p != null) p.setOnPreferenceChangeListener(this);
        }
    }

    @Override public void onResume() {
        super.onResume();
        ContentResolver cr = getActivity().getContentResolver();
        ListPreference sl = (ListPreference) findPreference("screen_timeout");
        int t = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        sl.setValue(String.valueOf(t));
        sl.setSummary("After " + fmtTime(t) + " of inactivity");
        CheckBoxPreference rot = (CheckBoxPreference) findPreference("accelerometer");
        rot.setChecked(Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1);
        ListPreference fs = (ListPreference) findPreference("font_size");
        float cur = Settings.System.getFloat(cr, Settings.System.FONT_SCALE, 1.0f);
        CharSequence[] vals = fs.getEntryValues();
        int best = 0;
        for (int i = 0; i < vals.length; i++)
            if (Math.abs(Float.parseFloat(vals[i].toString()) - cur) < Math.abs(Float.parseFloat(vals[best].toString()) - cur)) best = i;
        fs.setValueIndex(best);
        fs.setSummary(fs.getEntries()[best]);
        Preference sd = findPreference("screensaver");
        if (sd != null) {
            boolean on = Settings.Secure.getInt(cr, "screensaver_enabled", 0) != 0;
            sd.setSummary(on ? "On" : "Off");
        }
    }

    private static String fmtTime(int ms) {
        int s = ms / 1000;
        return s < 60 ? s + " seconds" : (s / 60) + (s == 60 ? " minute" : " minutes");
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        if (!Perm.ensureWrite(getActivity())) return false;
        ContentResolver cr = getActivity().getContentResolver();
        String k = p.getKey();
        if ("screen_timeout".equals(k)) {
            int ms = Integer.parseInt((String) v);
            Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, ms);
            p.setSummary("After " + fmtTime(ms) + " of inactivity");
            return true;
        }
        if ("accelerometer".equals(k)) {
            Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, ((Boolean) v) ? 1 : 0);
            return true;
        }
        if ("font_size".equals(k)) {
            Settings.System.putFloat(cr, Settings.System.FONT_SCALE, Float.parseFloat((String) v));
            ListPreference lp = (ListPreference) p;
            lp.setSummary(lp.getEntries()[lp.findIndexOfValue((String) v)]);
            return true;
        }
        return false;
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        try {
            if ("wallpaper".equals(k)) {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Select wallpaper from"));
                return true;
            }
            if ("screensaver".equals(k)) { startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS)); return true; }
            if ("wifi_display".equals(k)) { startActivity(new Intent(CAST)); return true; }
        } catch (Exception ignored) { }
        return super.onPreferenceTreeClick(ps, p);
    }
}
