package com.techno.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.preference.SwitchPreference;
import android.provider.Settings;
import android.widget.Toast;

/**
 * One fragment for every settings page. The page is chosen by the header's
 * <extra name="xml" value="..."/> and loaded from res/xml/<value>.xml.
 * Preference keys "act:<action>" launch that system settings action.
 */
public class PrefsFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private String name = "about";
    private int taps = 0;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        if (getArguments() != null) name = getArguments().getString("xml", "about");
        int id = getResources().getIdentifier(name, "xml", getActivity().getPackageName());
        addPreferencesFromResource(id);
        Preference sleep = findPreference("sleep");
        if (sleep != null) sleep.setOnPreferenceChangeListener(this);
        Preference rot = findPreference("rotate");
        if (rot != null) rot.setOnPreferenceChangeListener(this);
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
    }

    private void set(String key, CharSequence s) {
        Preference p = findPreference(key);
        if (p != null) p.setSummary(s);
    }

    private void refresh() {
        Context c = getActivity();
        if (name.equals("display")) {
            ContentResolver cr = c.getContentResolver();
            int t = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 30000);
            ListPreference sl = (ListPreference) findPreference("sleep");
            if (sl != null) { sl.setValue(String.valueOf(t)); sl.setSummary("After " + fmtTime(t) + " of inactivity"); }
            SwitchPreference rot = (SwitchPreference) findPreference("rotate");
            if (rot != null) rot.setChecked(Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1);
        }
    }

    private static String fmtTime(int ms) {
        int s = ms / 1000;
        return s < 60 ? s + " seconds" : (s / 60) + (s == 60 ? " minute" : " minutes");
    }
    private static String statusText(int s) {
        switch (s) { case 2: return "Charging"; case 3: return "Discharging"; case 4: return "Not charging"; case 5: return "Full"; default: return "Unknown"; }
    }
    private static String plugText(int p) {
        if ((p & 1) != 0) return "AC"; if ((p & 2) != 0) return "USB"; if ((p & 4) != 0) return "Wireless"; return "Unplugged";
    }
    private static String healthText(int h) {
        switch (h) { case 2: return "Good"; case 3: return "Overheat"; case 4: return "Dead"; case 5: return "Over voltage"; case 6: return "Failure"; case 7: return "Cold"; default: return "Unknown"; }
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        Context c = getActivity();
        if (!Settings.System.canWrite(c)) { requestWrite(); return false; }
        ContentResolver cr = c.getContentResolver();
        if ("sleep".equals(p.getKey())) {
            int ms = Integer.parseInt((String) v);
            Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, ms);
            p.setSummary("After " + fmtTime(ms) + " of inactivity");
            return true;
        }
        if ("rotate".equals(p.getKey())) {
            Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, ((Boolean) v) ? 1 : 0);
            return true;
        }
        return false;
    }

    private void requestWrite() {
        Context c = getActivity();
        Toast.makeText(c, "Allow \"Modify system settings\" for this app", Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName())));
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if (k != null) {
            if (k.startsWith("act:")) { launch(k.substring(4)); return true; }
            if (k.equals("internal:apps")) { startActivity(new Intent(getActivity(), AppsActivity.class)); return true; }
            if (k.equals("about_build")) {
                taps++;
                if (taps >= 7) { taps = 0; launch(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS); }
                else if (taps >= 4) Toast.makeText(getActivity(), (7 - taps) + " more taps to open Developer options", Toast.LENGTH_SHORT).show();
                return true;
            }
        }
        return super.onPreferenceTreeClick(ps, p);
    }

    private void launch(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception e2) { Toast.makeText(getActivity(), "Can't open that screen", Toast.LENGTH_SHORT).show(); }
        }
    }
}
