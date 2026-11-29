package com.techno.settings;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceFragment;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;
import android.util.Log;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * About phone, ported from AOSP 4.4.4 DeviceInfoSettings with its own device_info_settings.xml: same rows, order,
 * summaries, hidden-row rules, 3-tap Android version egg and 7-tap Build number countdown.
 * Differences: Status opens this app's Status page; Developer options can only be switched on by the system, so the
 * countdown only records that you "are a developer"; hidden APIs (SystemProperties, SELinux) are read in other ways.
 * "Android security patch level" and "Manufacturer" are not in AOSP 4.4, so they only appear when you mock them.
 */
public class AboutFragment extends PreferenceFragment {
    private static final String LOG_TAG = "DeviceInfoSettings";

    private static final String FILENAME_PROC_VERSION = "/proc/version";
    private static final String FILENAME_MSV = "/sys/board_properties/soc/msv";

    private static final String KEY_CONTAINER = "container";
    private static final String KEY_TEAM = "team";
    private static final String KEY_CONTRIBUTORS = "contributors";
    private static final String KEY_REGULATORY_INFO = "regulatory_info";
    private static final String KEY_TERMS = "terms";
    private static final String KEY_LICENSE = "license";
    private static final String KEY_COPYRIGHT = "copyright";
    private static final String KEY_SYSTEM_UPDATE_SETTINGS = "system_update_settings";
    private static final String PROPERTY_URL_SAFETYLEGAL = "ro.url.safetylegal";
    private static final String PROPERTY_SELINUX_STATUS = "ro.build.selinux";
    private static final String KEY_KERNEL_VERSION = "kernel_version";
    private static final String KEY_BUILD_NUMBER = "build_number";
    private static final String KEY_DEVICE_MODEL = "device_model";
    private static final String KEY_SELINUX_STATUS = "selinux_status";
    private static final String KEY_BASEBAND_VERSION = "baseband_version";
    private static final String KEY_FIRMWARE_VERSION = "firmware_version";
    private static final String KEY_UPDATE_SETTING = "additional_system_update_settings";
    private static final String KEY_EQUIPMENT_ID = "fcc_equipment_id";
    private static final String PROPERTY_EQUIPMENT_ID = "ro.ril.fccid";
    private static final String KEY_STATUS_INFO = "status_info";

    static final int TAPS_TO_BE_A_DEVELOPER = 7;

    long[] mHits = new long[3];
    int mDevHitCountdown;
    Toast mDevHitToast;

    private static final int UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY = 1;

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);

        addPreferencesFromResource(R.xml.device_info_settings);
        final Context c = getActivity();

        setStringSummary(KEY_FIRMWARE_VERSION, Larp.androidVersion(c));
        findPreference(KEY_FIRMWARE_VERSION).setEnabled(true);
        // Build.getRadioVersion() is the public way to read gsm.version.baseband
        String baseband = Build.getRadioVersion();
        if (baseband == null || baseband.length() == 0) baseband = SysProp.get("gsm.version.baseband", getResources().getString(R.string.device_info_default));
        setStringSummary(KEY_BASEBAND_VERSION, Larp.mocked(c, "baseband", baseband));
        setValueSummary(KEY_EQUIPMENT_ID, PROPERTY_EQUIPMENT_ID);
        setStringSummary(KEY_DEVICE_MODEL, Larp.phoneModel(c));
        setStringSummary(KEY_BUILD_NUMBER, Larp.mocked(c, "build", Build.DISPLAY));
        findPreference(KEY_BUILD_NUMBER).setEnabled(true);
        findPreference(KEY_KERNEL_VERSION).setSummary(Larp.mocked(c, "kernel", getFormattedKernelVersion()));

        String mode = SysProp.selinuxMode();
        if (mode != null) {
            if (mode.equalsIgnoreCase("Disabled")) {
                setStringSummary(KEY_SELINUX_STATUS, getResources().getString(R.string.selinux_status_disabled));
            } else if (mode.equalsIgnoreCase("Permissive")) {
                setStringSummary(KEY_SELINUX_STATUS, getResources().getString(R.string.selinux_status_permissive));
            }
        }

        // Remove selinux information if property is not present (and the mode can't be read either)
        if (mode == null) {
            removePreferenceIfPropertyMissing(getPreferenceScreen(), KEY_SELINUX_STATUS, PROPERTY_SELINUX_STATUS);
        }

        // Remove Safety information preference if PROPERTY_URL_SAFETYLEGAL is not set
        removePreferenceIfPropertyMissing(getPreferenceScreen(), "safetylegal", PROPERTY_URL_SAFETYLEGAL);

        // Remove Equipment id preference if FCC ID is not set by RIL
        removePreferenceIfPropertyMissing(getPreferenceScreen(), KEY_EQUIPMENT_ID, PROPERTY_EQUIPMENT_ID);

        // Remove Baseband version if wifi-only device
        if (isWifiOnly(c)) {
            getPreferenceScreen().removePreference(findPreference(KEY_BASEBAND_VERSION));
        }

        /*
         * Settings is a generic app and should not contain any device-specific info.
         */
        final Activity act = getActivity();
        // These are contained in the "container" preference group
        PreferenceGroup parentPreference = (PreferenceGroup) findPreference(KEY_CONTAINER);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_TERMS,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_LICENSE,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_COPYRIGHT,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_TEAM,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);

        // These are contained by the root preference screen
        parentPreference = getPreferenceScreen();
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_SYSTEM_UPDATE_SETTINGS,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_CONTRIBUTORS,
                UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY);
        // AOSP hides these unless the device overlay enables them; here they show when the device has a screen for them.
        removePreference(KEY_UPDATE_SETTING);
        updatePreferenceToSpecificActivityOrRemove(act, parentPreference, KEY_REGULATORY_INFO, 0);

        // Not part of AOSP 4.4: only shown while the matching mock is on.
        addMockedRow("manufacturer", "Manufacturer", Build.MANUFACTURER, KEY_DEVICE_MODEL);
        addMockedRow("patch", "Android security patch level", Build.VERSION.SECURITY_PATCH, KEY_FIRMWARE_VERSION);

        // The Status row opens this app's Status page, not the system one.
        Preference status = findPreference(KEY_STATUS_INFO);
        if (status != null) status.setIntent(null);
    }

    private void addMockedRow(String mockKey, String title, String real, String afterKey) {
        if (!Larp.mockOn(getActivity(), mockKey)) return;
        Preference after = findPreference(afterKey);
        Preference p = new Preference(getActivity(), null, android.R.attr.preferenceInformationStyle);
        p.setKey("mock_" + mockKey);
        p.setTitle(title);
        p.setSummary(Larp.mocked(getActivity(), mockKey, real));
        p.setOrder(after == null ? getPreferenceScreen().getPreferenceCount() : after.getOrder() + 1);
        getPreferenceScreen().addPreference(p);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Taps needed before "you are a developer": none if that was already recorded.
        mDevHitCountdown = Larp.devUnlocked(getActivity()) ? -1 : TAPS_TO_BE_A_DEVELOPER;
        mDevHitToast = null;
    }

    @Override
    public boolean onPreferenceTreeClick(PreferenceScreen preferenceScreen, Preference preference) {
        String key = preference.getKey();
        if (KEY_STATUS_INFO.equals(key)) {
            if (getActivity() instanceof PreferenceActivity) {
                ((PreferenceActivity) getActivity()).startPreferencePanel(StatusFragment.class.getName(), null,
                        R.string.device_status_activity_title, null, this, 0);
            }
            return true;
        }
        if (KEY_FIRMWARE_VERSION.equals(key)) {
            System.arraycopy(mHits, 1, mHits, 0, mHits.length - 1);
            mHits[mHits.length - 1] = SystemClock.uptimeMillis();
            if (mHits[0] >= (SystemClock.uptimeMillis() - 500)) {
                Intent intent = new Intent(Intent.ACTION_MAIN);
                intent.setClassName("android", "com.android.internal.app.PlatLogoActivity");
                try {
                    startActivity(intent);
                } catch (Exception e) {
                    Log.e(LOG_TAG, "Unable to start activity " + intent.toString());
                }
            }
        } else if (KEY_BUILD_NUMBER.equals(key)) {
            // Update the developer-mode countdown on each tap
            if (mDevHitCountdown > 0) {
                mDevHitCountdown--;
                if (mDevHitCountdown == 0) {
                    Larp.setDevUnlocked(getActivity(), true);
                    if (mDevHitToast != null) {
                        mDevHitToast.cancel();
                    }
                    mDevHitToast = Toast.makeText(getActivity(), R.string.show_dev_on, Toast.LENGTH_LONG);
                    mDevHitToast.show();
                } else if (mDevHitCountdown > 0 && mDevHitCountdown < (TAPS_TO_BE_A_DEVELOPER - 2)) {
                    if (mDevHitToast != null) {
                        mDevHitToast.cancel();
                    }
                    mDevHitToast = Toast.makeText(getActivity(), getResources().getQuantityString(
                            R.plurals.show_dev_countdown, mDevHitCountdown, mDevHitCountdown),
                            Toast.LENGTH_SHORT);
                    mDevHitToast.show();
                }
            } else if (mDevHitCountdown < 0) {
                if (mDevHitToast != null) {
                    mDevHitToast.cancel();
                }
                mDevHitToast = Toast.makeText(getActivity(), R.string.show_dev_already, Toast.LENGTH_LONG);
                mDevHitToast.show();
            }
        }
        return super.onPreferenceTreeClick(preferenceScreen, preference);
    }

    private void removePreference(String key) {
        Preference p = findPreference(key);
        if (p != null) getPreferenceScreen().removePreference(p);
    }

    private void removePreferenceIfPropertyMissing(PreferenceGroup preferenceGroup, String preference, String property) {
        if (SysProp.get(property, "").equals("")) {
            // Property is missing so remove preference from group
            try {
                preferenceGroup.removePreference(findPreference(preference));
            } catch (RuntimeException e) {
                Log.d(LOG_TAG, "Property '" + property + "' missing and no '" + preference + "' preference");
            }
        }
    }

    private void setStringSummary(String preference, String value) {
        try {
            findPreference(preference).setSummary(value);
        } catch (RuntimeException e) {
            findPreference(preference).setSummary(getResources().getString(R.string.device_info_default));
        }
    }

    private void setValueSummary(String preference, String property) {
        try {
            findPreference(preference).setSummary(
                    SysProp.get(property, getResources().getString(R.string.device_info_default)));
        } catch (RuntimeException e) {
            // No recovery
        }
    }

    private static boolean isWifiOnly(Context c) {
        return !c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    /** Port of Utils.updatePreferenceToSpecificActivityOrRemove: use the system app's screen for an action, or hide the row. */
    private static boolean updatePreferenceToSpecificActivityOrRemove(Context context,
            PreferenceGroup parentPreferenceGroup, String preferenceKey, int flags) {
        Preference preference = parentPreferenceGroup.findPreference(preferenceKey);
        if (preference == null) {
            return false;
        }
        Intent intent = preference.getIntent();
        if (intent != null) {
            // Find the activity that is in the system image
            PackageManager pm = context.getPackageManager();
            List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
            int listSize = list.size();
            for (int i = 0; i < listSize; i++) {
                ResolveInfo resolveInfo = list.get(i);
                if ((resolveInfo.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                    // Replace the intent with this specific activity
                    preference.setIntent(new Intent().setClassName(
                            resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name));
                    if ((flags & UPDATE_PREFERENCE_FLAG_SET_TITLE_TO_MATCHING_ACTIVITY) != 0) {
                        // Set the preference title to the activity's label
                        preference.setTitle(resolveInfo.loadLabel(pm));
                    }
                    return true;
                }
            }
        }
        // Did not find a matching activity, so remove the preference
        parentPreferenceGroup.removePreference(preference);
        return true;
    }

    private static String readLine(String filename) throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(filename), 256);
        try {
            return reader.readLine();
        } finally {
            reader.close();
        }
    }

    public static String getFormattedKernelVersion() {
        try {
            return formatKernelVersion(readLine(FILENAME_PROC_VERSION));
        } catch (Exception e) {
            // Android 11+ stops apps reading /proc/version; the plain kernel release is still available.
            String release = System.getProperty("os.version");
            return release == null || release.length() == 0 ? "Unavailable" : release;
        }
    }

    public static String formatKernelVersion(String rawKernelVersion) {
        // Example (see tests for more):
        // Linux version 3.0.31-g6fb96c9 (android-build@xxx.xxx.xxx.xxx.com) \
        //     (gcc version 4.6.x-xxx 20120106 (prerelease) (GCC) ) #1 SMP PREEMPT \
        //     Thu Jun 28 11:02:39 PDT 2012
        final String PROC_VERSION_REGEX =
                "Linux version (\\S+) " + /* group 1: "3.0.31-g6fb96c9" */
                "\\((\\S+?)\\) " +        /* group 2: "x@y.com" (kernel builder) */
                "(?:\\(gcc.+? \\)) " +    /* ignore: GCC version information */
                "(#\\d+) " +              /* group 3: "#1" */
                "(?:.*?)?" +              /* ignore: optional SMP, PREEMPT, and any CONFIG_FLAGS */
                "((Sun|Mon|Tue|Wed|Thu|Fri|Sat).+)"; /* group 4: "Thu Jun 28 11:02:39 PDT 2012" */

        Matcher m = Pattern.compile(PROC_VERSION_REGEX).matcher(rawKernelVersion);
        if (!m.matches()) {
            Log.e(LOG_TAG, "Regex did not match on /proc/version: " + rawKernelVersion);
            return "Unavailable";
        } else if (m.groupCount() < 4) {
            Log.e(LOG_TAG, "Regex match on /proc/version only returned " + m.groupCount() + " groups");
            return "Unavailable";
        }
        return m.group(1) + "\n" +                 // 3.0.31-g6fb96c9
                m.group(2) + " " + m.group(3) + "\n" + // x@y.com #1
                m.group(4);                            // Thu Jun 28 11:02:39 PDT 2012
    }
}
