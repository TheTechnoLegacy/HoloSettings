package com.techno.settings;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Accessibility page after AOSP 4.4 AccessibilitySettings: installed services with their On/Off state, then system options.
 * Turning a service on or off is system-only, so a tap opens the service's own settings when it is on, otherwise the system screen.
 */
public class AccessibilityFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private PreferenceScreen ps;
    private PreferenceCategory services, system;
    private CheckBoxPreference largeText, rotate;
    private final List<AccessibilityServiceInfo> infos = new ArrayList<AccessibilityServiceInfo>();
    private final Set<String> enabledIds = new HashSet<String>();

    private boolean resolves(String action) { return getActivity().getPackageManager().resolveActivity(new Intent(action), 0) != null; }

    private PreferenceCategory cat(String t) {
        PreferenceCategory c = new PreferenceCategory(getActivity());
        c.setTitle(t);
        ps.addPreference(c);
        return c;
    }

    private CheckBoxPreference check(String key, String title) {
        CheckBoxPreference p = new CheckBoxPreference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        p.setPersistent(false);
        p.setOnPreferenceChangeListener(this);
        system.addPreference(p);
        return p;
    }

    private void row(PreferenceCategory c, String key, String title, String summary) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        if (summary != null) p.setSummary(summary);
        c.addPreference(p);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        ps = getPreferenceManager().createPreferenceScreen(getActivity());
        setPreferenceScreen(ps);
        services = cat("Services");
        system = cat("System");
        largeText = check("toggle_large_text_preference", "Large text");
        rotate = check("toggle_rotate_preference", "Auto-rotate screen");
        if (resolves("com.android.settings.TTS_SETTINGS")) row(system, "act:com.android.settings.TTS_SETTINGS", "Text-to-speech output", null);
        if (resolves("android.settings.CAPTIONING_SETTINGS")) row(system, "act:android.settings.CAPTIONING_SETTINGS", "Captions", null);
        row(system, "act:" + Settings.ACTION_ACCESSIBILITY_SETTINGS, "All accessibility settings", "Switch services on or off in the system Settings");
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        ContentResolver cr = c.getContentResolver();
        PackageManager pm = c.getPackageManager();
        AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
        infos.clear();
        infos.addAll(am.getInstalledAccessibilityServiceList());
        enabledIds.clear();
        for (AccessibilityServiceInfo i : am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            enabledIds.add(i.getId());
        final PackageManager fpm = pm;
        Collections.sort(infos, new Comparator<AccessibilityServiceInfo>() {
            @Override public int compare(AccessibilityServiceInfo a, AccessibilityServiceInfo b) {
                return String.valueOf(a.getResolveInfo().loadLabel(fpm)).compareToIgnoreCase(String.valueOf(b.getResolveInfo().loadLabel(fpm)));
            }
        });
        services.removeAll();
        for (int n = 0; n < infos.size(); n++) {
            AccessibilityServiceInfo i = infos.get(n);
            Preference p = new Preference(c);
            p.setKey("svc:" + n);
            p.setTitle(i.getResolveInfo().loadLabel(pm));
            p.setSummary(enabledIds.contains(i.getId()) ? "On" : "Off");
            p.setIcon(i.getResolveInfo().loadIcon(pm));
            services.addPreference(p);
        }
        if (infos.isEmpty()) {
            Preference p = new Preference(c);
            p.setTitle("No installed services");
            p.setSelectable(false);
            services.addPreference(p);
        }
        largeText.setChecked(Settings.System.getFloat(cr, Settings.System.FONT_SCALE, 1f) >= 1.3f);
        rotate.setChecked(Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1);
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        if (!Perm.ensureWrite(getActivity())) return false;
        ContentResolver cr = getActivity().getContentResolver();
        boolean on = (Boolean) v;
        if (p == largeText) Settings.System.putFloat(cr, Settings.System.FONT_SCALE, on ? 1.3f : 1.0f);
        else if (p == rotate) Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, on ? 1 : 0);
        return true;
    }

    private void go(Intent i) {
        try { startActivity(i); }
        catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { } }
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen s, Preference p) {
        String k = p.getKey();
        if (k == null) return super.onPreferenceTreeClick(s, p);
        if (k.startsWith("act:")) { go(new Intent(k.substring(4))); return true; }
        if (k.startsWith("svc:")) {
            AccessibilityServiceInfo i = infos.get(Integer.parseInt(k.substring(4)));
            String act = i.getSettingsActivityName();
            if (act != null && act.length() > 0 && enabledIds.contains(i.getId())) {
                go(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(i.getResolveInfo().serviceInfo.packageName, act)));
            } else {
                go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
            return true;
        }
        return super.onPreferenceTreeClick(s, p);
    }
}
