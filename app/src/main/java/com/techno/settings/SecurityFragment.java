package com.techno.settings;

import android.app.admin.DevicePolicyManager;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import java.util.List;

/**
 * Security page after AOSP 4.4 SecuritySettings. Reading the state works; setting or changing a screen lock,
 * encrypting, and device-admin or unknown-source switches are system-only, so those rows open the system screens.
 */
public class SecurityFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private PreferenceScreen ps;
    private Preference lock, encrypt, admins;
    private CheckBoxPreference showPw;

    private PreferenceCategory cat(String title) {
        PreferenceCategory c = new PreferenceCategory(getActivity());
        c.setTitle(title);
        ps.addPreference(c);
        return c;
    }

    private Preference row(PreferenceCategory c, String key, String title, String summary) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        if (summary != null) p.setSummary(summary);
        c.addPreference(p);
        return p;
    }

    private boolean resolves(Intent i) { return getActivity().getPackageManager().resolveActivity(i, 0) != null; }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        ps = getPreferenceManager().createPreferenceScreen(getActivity());
        setPreferenceScreen(ps);

        PreferenceCategory screen = cat("Screen security");
        lock = row(screen, "screen_lock", "Screen lock", null);

        PreferenceCategory enc = cat("Encryption");
        encrypt = row(enc, "encryption", "Encrypt phone", null);

        PreferenceCategory pw = cat("Passwords");
        showPw = new CheckBoxPreference(getActivity());
        showPw.setKey("show_password");
        showPw.setTitle("Make passwords visible");
        showPw.setPersistent(false);
        showPw.setOnPreferenceChangeListener(this);
        pw.addPreference(showPw);

        PreferenceCategory adm = cat("Device administration");
        admins = row(adm, "device_admin", "Device administrators", "View or deactivate device administrators");
        row(adm, "unknown_sources", "Unknown sources", "Allow installation of apps from unknown sources");

        PreferenceCategory cred = cat("Credential storage");
        if (resolves(new Intent("android.credentials.INSTALL")))
            row(cred, "install_credentials", "Install from storage", "Install certificates from storage");
        if (resolves(new Intent("com.android.settings.TRUSTED_CREDENTIALS")))
            row(cred, "trusted_credentials", "Trusted credentials", "Display trusted CA certificates");
        if (cred.getPreferenceCount() == 0) ps.removePreference(cred);
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        boolean secure = Build.VERSION.SDK_INT >= 23 ? km.isDeviceSecure() : km.isKeyguardSecure();
        lock.setSummary(secure ? "Secured with a PIN, pattern or password" : "None or swipe");

        DevicePolicyManager dpm = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        int es = dpm.getStorageEncryptionStatus();
        boolean done = es == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE || es == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY
                || (Build.VERSION.SDK_INT >= 24 && es == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER);
        encrypt.setTitle(done ? "Phone encrypted" : "Encrypt phone");
        encrypt.setSummary(es == DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED ? "Not supported on this device"
                : es == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVATING ? "Encrypting\u2026"
                : done ? "Encrypted" : "Not encrypted");

        showPw.setChecked(Settings.System.getInt(c.getContentResolver(), Settings.System.TEXT_SHOW_PASSWORD, 1) != 0);

        int n = 0;
        try { List<ComponentName> a = dpm.getActiveAdmins(); n = a == null ? 0 : a.size(); } catch (Exception ignored) { }
        admins.setSummary(n == 0 ? "No active device administrators" : n + " active. View or deactivate them.");
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        if (!Perm.ensureWrite(getActivity())) return false;
        Settings.System.putInt(getActivity().getContentResolver(), Settings.System.TEXT_SHOW_PASSWORD, ((Boolean) v) ? 1 : 0);
        return true;
    }

    private void go(Intent i) {
        try { startActivity(i); }
        catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception ignored) { } }
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen s, Preference p) {
        String k = p.getKey();
        if (k == null) return super.onPreferenceTreeClick(s, p);
        switch (k) {
            case "screen_lock": go(new Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)); return true;
            case "encryption": go(new Intent(Settings.ACTION_SECURITY_SETTINGS)); return true;
            case "device_admin":
                go(new Intent().setComponent(new ComponentName("com.android.settings", "com.android.settings.DeviceAdminSettings")));
                return true;
            case "unknown_sources":
                go(Build.VERSION.SDK_INT >= 26 ? new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) : new Intent(Settings.ACTION_SECURITY_SETTINGS));
                return true;
            case "install_credentials": go(new Intent("android.credentials.INSTALL")); return true;
            case "trusted_credentials": go(new Intent("com.android.settings.TRUSTED_CREDENTIALS")); return true;
        }
        return super.onPreferenceTreeClick(s, p);
    }
}
