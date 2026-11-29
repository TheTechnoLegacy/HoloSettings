package com.techno.settings;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.widget.Toast;
import java.util.Locale;

/**
 * Port of AOSP 4.4.4 AdvancedWifiSettings. These are system-wide settings; reading works, but writing needs the
 * system's own permission, so a change that Android refuses is undone with a note. The frequency band is hidden
 * (platform API); the MAC address is usually "Unavailable" because Android hides it from apps.
 */
public class WifiAdvancedFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private static final String KEY_MAC_ADDRESS = "mac_address";
    private static final String KEY_CURRENT_IP_ADDRESS = "current_ip_address";
    private static final String KEY_FREQUENCY_BAND = "frequency_band";
    private static final String KEY_NOTIFY_OPEN_NETWORKS = "notify_open_networks";
    private static final String KEY_SLEEP_POLICY = "sleep_policy";
    private static final String KEY_POOR_NETWORK_DETECTION = "wifi_poor_network_detection";
    private static final String KEY_SCAN_ALWAYS_AVAILABLE = "wifi_scan_always_available";
    private static final String KEY_INSTALL_CREDENTIALS = "install_credentials";
    private static final String KEY_SUSPEND_OPTIMIZATIONS = "suspend_optimizations";

    // Settings.Global keys (some constants are hidden)
    private static final String G_NOTIFY = "wifi_networks_available_notification_on";
    private static final String G_SLEEP = "wifi_sleep_policy";
    private static final String G_POOR = "wifi_watchdog_poor_network_test_enabled";
    private static final String G_SCAN = "wifi_scan_always_enabled";
    private static final String G_SUSPEND = "wifi_suspend_optimizations_enabled";

    private WifiManager mWifiManager;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.wifi_advanced_settings);
        mWifiManager = (WifiManager) getActivity().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    @Override
    public void onResume() {
        super.onResume();
        initPreferences();
        refreshWifiInfo();
    }

    private boolean wifiOnly() {
        return !getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    private void initPreferences() {
        Context c = getActivity();
        CheckBoxPreference notifyOpenNetworks = (CheckBoxPreference) findPreference(KEY_NOTIFY_OPEN_NETWORKS);
        notifyOpenNetworks.setChecked(Settings.Global.getInt(c.getContentResolver(), G_NOTIFY, 0) == 1);
        notifyOpenNetworks.setEnabled(mWifiManager.isWifiEnabled());

        CheckBoxPreference poorNetworkDetection = (CheckBoxPreference) findPreference(KEY_POOR_NETWORK_DETECTION);
        if (poorNetworkDetection != null) {
            if (wifiOnly()) {
                getPreferenceScreen().removePreference(poorNetworkDetection);
            } else {
                poorNetworkDetection.setChecked(Settings.Global.getInt(c.getContentResolver(), G_POOR, 1) == 1);
            }
        }

        CheckBoxPreference scanAlwaysAvailable = (CheckBoxPreference) findPreference(KEY_SCAN_ALWAYS_AVAILABLE);
        scanAlwaysAvailable.setChecked(Settings.Global.getInt(c.getContentResolver(), G_SCAN, 0) == 1);

        Preference install = findPreference(KEY_INSTALL_CREDENTIALS);
        Intent intent = new Intent("android.credentials.INSTALL");
        if (c.getPackageManager().resolveActivity(intent, 0) == null) {
            getPreferenceScreen().removePreference(install);
        } else {
            install.setIntent(intent);
        }

        CheckBoxPreference suspendOptimizations = (CheckBoxPreference) findPreference(KEY_SUSPEND_OPTIMIZATIONS);
        suspendOptimizations.setChecked(Settings.Global.getInt(c.getContentResolver(), G_SUSPEND, 1) == 1);

        // Frequency band: WifiManager.isDualBandSupported()/getFrequencyBand() are hidden, so the row is not shown.
        Preference frequencyPref = findPreference(KEY_FREQUENCY_BAND);
        if (frequencyPref != null) getPreferenceScreen().removePreference(frequencyPref);

        ListPreference sleepPolicyPref = (ListPreference) findPreference(KEY_SLEEP_POLICY);
        if (sleepPolicyPref != null) {
            if (wifiOnly()) {
                sleepPolicyPref.setEntries(R.array.wifi_sleep_policy_entries_wifi_only);
            }
            sleepPolicyPref.setOnPreferenceChangeListener(this);
            int value = Settings.Global.getInt(c.getContentResolver(), G_SLEEP, 2); // 2 = never
            String stringValue = String.valueOf(value);
            sleepPolicyPref.setValue(stringValue);
            updateSleepPolicySummary(sleepPolicyPref, stringValue);
        }
    }

    private void updateSleepPolicySummary(Preference sleepPolicyPref, String value) {
        if (value != null) {
            String[] values = getResources().getStringArray(R.array.wifi_sleep_policy_values);
            final int summaryArrayResId = wifiOnly() ? R.array.wifi_sleep_policy_entries_wifi_only : R.array.wifi_sleep_policy_entries;
            String[] summaries = getResources().getStringArray(summaryArrayResId);
            for (int i = 0; i < values.length; i++) {
                if (value.equals(values[i])) {
                    if (i < summaries.length) {
                        sleepPolicyPref.setSummary(summaries[i]);
                        return;
                    }
                }
            }
        }
        sleepPolicyPref.setSummary("");
    }

    private void refused() {
        Toast.makeText(getActivity(), "Android only lets the system Settings app change this", Toast.LENGTH_LONG).show();
    }

    @Override
    public boolean onPreferenceTreeClick(PreferenceScreen screen, Preference preference) {
        String key = preference.getKey();
        String column = null;
        if (KEY_NOTIFY_OPEN_NETWORKS.equals(key)) column = G_NOTIFY;
        else if (KEY_POOR_NETWORK_DETECTION.equals(key)) column = G_POOR;
        else if (KEY_SUSPEND_OPTIMIZATIONS.equals(key)) column = G_SUSPEND;
        else if (KEY_SCAN_ALWAYS_AVAILABLE.equals(key)) column = G_SCAN;
        if (column == null) return super.onPreferenceTreeClick(screen, preference);

        CheckBoxPreference cb = (CheckBoxPreference) preference;
        try {
            Settings.Global.putInt(getActivity().getContentResolver(), column, cb.isChecked() ? 1 : 0);
        } catch (SecurityException e) {
            cb.setChecked(!cb.isChecked());
            refused();
        }
        return true;
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (KEY_SLEEP_POLICY.equals(preference.getKey())) {
            try {
                int value = Integer.parseInt((String) newValue);
                Settings.Global.putInt(getActivity().getContentResolver(), G_SLEEP, value);
                updateSleepPolicySummary(preference, (String) newValue);
            } catch (NumberFormatException e) {
                Toast.makeText(getActivity(), R.string.wifi_setting_sleep_policy_error, Toast.LENGTH_SHORT).show();
                return false;
            } catch (SecurityException e) {
                refused();
                return false;
            }
        }
        return true;
    }

    private void refreshWifiInfo() {
        WifiInfo wifiInfo = mWifiManager.getConnectionInfo();

        Preference wifiMacAddressPref = findPreference(KEY_MAC_ADDRESS);
        String macAddress = wifiInfo == null ? null : wifiInfo.getMacAddress();
        wifiMacAddressPref.setSummary(macAddress == null || macAddress.equals("02:00:00:00:00:00")
                ? getActivity().getString(R.string.status_unavailable) : macAddress);

        Preference wifiIpAddressPref = findPreference(KEY_CURRENT_IP_ADDRESS);
        String ipAddress = null;
        if (wifiInfo != null && wifiInfo.getIpAddress() != 0) {
            int a = wifiInfo.getIpAddress();
            ipAddress = String.format(Locale.US, "%d.%d.%d.%d", a & 0xff, (a >> 8) & 0xff, (a >> 16) & 0xff, (a >> 24) & 0xff);
        }
        wifiIpAddressPref.setSummary(ipAddress == null ? getActivity().getString(R.string.status_unavailable) : ipAddress);
    }
}
