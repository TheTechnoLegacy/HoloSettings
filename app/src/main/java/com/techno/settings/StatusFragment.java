package com.techno.settings;

import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.telephony.PhoneNumberUtils;
import android.telephony.PhoneStateListener;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Status page, ported from AOSP 4.4.4 deviceinfo.Status with its own device_info_status.xml: same rows and wording.
 * Rows AOSP fills from internal telephony classes (CDMA MEID/MIN/PRL, ICCID, cell-broadcast area info, WiMAX) are removed.
 * IMEI, phone number and the radio rows need the phone permission, and Android often withholds them from apps.
 */
public class StatusFragment extends PreferenceFragment {
    private static final String KEY_DATA_STATE = "data_state";
    private static final String KEY_SERVICE_STATE = "service_state";
    private static final String KEY_OPERATOR_NAME = "operator_name";
    private static final String KEY_ROAMING_STATE = "roaming_state";
    private static final String KEY_NETWORK_TYPE = "network_type";
    private static final String KEY_LATEST_AREA_INFO = "latest_area_info";
    private static final String KEY_PHONE_NUMBER = "number";
    private static final String KEY_IMEI_SV = "imei_sv";
    private static final String KEY_IMEI = "imei";
    private static final String KEY_PRL_VERSION = "prl_version";
    private static final String KEY_MIN_NUMBER = "min_number";
    private static final String KEY_MEID_NUMBER = "meid_number";
    private static final String KEY_SIGNAL_STRENGTH = "signal_strength";
    private static final String KEY_BATTERY_STATUS = "battery_status";
    private static final String KEY_BATTERY_LEVEL = "battery_level";
    private static final String KEY_IP_ADDRESS = "wifi_ip_address";
    private static final String KEY_WIFI_MAC_ADDRESS = "wifi_mac_address";
    private static final String KEY_BT_ADDRESS = "bt_address";
    private static final String KEY_SERIAL_NUMBER = "serial_number";
    private static final String KEY_ICC_ID = "icc_id";
    private static final String KEY_WIMAX_MAC_ADDRESS = "wimax_mac_address";
    private static final String[] PHONE_RELATED_ENTRIES = {
            KEY_DATA_STATE, KEY_SERVICE_STATE, KEY_OPERATOR_NAME, KEY_ROAMING_STATE, KEY_NETWORK_TYPE,
            KEY_LATEST_AREA_INFO, KEY_PHONE_NUMBER, KEY_IMEI, KEY_IMEI_SV, KEY_PRL_VERSION, KEY_MIN_NUMBER,
            KEY_MEID_NUMBER, KEY_SIGNAL_STRENGTH, KEY_ICC_ID
    };

    private static final int EVENT_UPDATE_STATS = 500;
    private static final String PHONE = "android.permission.READ_PHONE_STATE";

    private TelephonyManager mTelephonyManager;
    private Resources mRes;
    private Preference mSignalStrength;
    private Preference mUptime;
    private String sUnknown;
    private Preference mBatteryStatus;
    private Preference mBatteryLevel;
    private boolean mPhoneRows;
    private ServiceState mServiceState;

    private Handler mHandler;

    private static class MyHandler extends Handler {
        private WeakReference<StatusFragment> mStatus;

        public MyHandler(StatusFragment fragment) {
            mStatus = new WeakReference<StatusFragment>(fragment);
        }

        @Override
        public void handleMessage(Message msg) {
            StatusFragment status = mStatus.get();
            if (status == null) {
                return;
            }
            switch (msg.what) {
                case EVENT_UPDATE_STATS:
                    status.updateTimes();
                    sendEmptyMessageDelayed(EVENT_UPDATE_STATS, 1000);
                    break;
            }
        }
    }

    private BroadcastReceiver mBatteryInfoReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                mBatteryLevel.setSummary(getBatteryPercentage(intent));
                mBatteryStatus.setSummary(getBatteryStatus(getResources(), intent));
            }
        }
    };

    private PhoneStateListener mPhoneStateListener = new PhoneStateListener() {
        @Override
        public void onDataConnectionStateChanged(int state) {
            updateDataState();
            updateNetworkType();
        }

        @Override
        public void onServiceStateChanged(ServiceState serviceState) {
            mServiceState = serviceState;
            updateServiceState(serviceState);
            updateSignalStrength(null);
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength signalStrength) {
            updateSignalStrength(signalStrength);
        }
    };

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);
        mHandler = new MyHandler(this);

        mTelephonyManager = (TelephonyManager) getActivity().getSystemService(Context.TELEPHONY_SERVICE);

        addPreferencesFromResource(R.xml.device_info_status);
        mBatteryLevel = findPreference(KEY_BATTERY_LEVEL);
        mBatteryStatus = findPreference(KEY_BATTERY_STATUS);

        mRes = getResources();
        sUnknown = mRes.getString(R.string.device_info_default);
        mSignalStrength = findPreference(KEY_SIGNAL_STRENGTH);
        mUptime = findPreference("up_time");

        mPhoneRows = getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        if (!mPhoneRows) {
            for (String key : PHONE_RELATED_ENTRIES) {
                removePreferenceFromScreen(key);
            }
        } else {
            // GSM layout, as AOSP does for a non-CDMA phone: CDMA-only rows and the cell-broadcast row go away.
            removePreferenceFromScreen(KEY_PRL_VERSION);
            removePreferenceFromScreen(KEY_MEID_NUMBER);
            removePreferenceFromScreen(KEY_MIN_NUMBER);
            removePreferenceFromScreen(KEY_ICC_ID);
            removePreferenceFromScreen(KEY_LATEST_AREA_INFO);
            if (getActivity().checkSelfPermission(PHONE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{PHONE}, 1); // IMEI, number and radio state need it
            }
            fillPhoneRows();
        }

        removePreferenceFromScreen(KEY_WIMAX_MAC_ADDRESS); // ConnectivityManager.TYPE_WIMAX no longer exists
        setWifiStatus();
        setBtStatus();
        setIpAddressStatus();

        String serial = Build.SERIAL;
        if (serial != null && !serial.equals("") && !serial.equals("unknown")) {
            setSummaryText(KEY_SERIAL_NUMBER, serial);
        } else {
            removePreferenceFromScreen(KEY_SERIAL_NUMBER);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (mPhoneRows) fillPhoneRows();
    }

    private void fillPhoneRows() {
        String imei = null, sv = null, rawNumber = null;
        try { imei = mTelephonyManager.getDeviceId(); } catch (SecurityException ignored) { }
        try { sv = mTelephonyManager.getDeviceSoftwareVersion(); } catch (SecurityException ignored) { }
        try { rawNumber = mTelephonyManager.getLine1Number(); } catch (SecurityException ignored) { }
        setSummaryText(KEY_IMEI, imei);
        setSummaryText(KEY_IMEI_SV, sv);
        String formattedNumber = null;
        if (!TextUtils.isEmpty(rawNumber)) {
            formattedNumber = PhoneNumberUtils.formatNumber(rawNumber);
        }
        setSummaryText(KEY_PHONE_NUMBER, formattedNumber);
        updateDataState();
        updateNetworkType();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mPhoneRows) {
            updateDataState();
            try {
                mTelephonyManager.listen(mPhoneStateListener, PhoneStateListener.LISTEN_DATA_CONNECTION_STATE
                        | PhoneStateListener.LISTEN_SERVICE_STATE | PhoneStateListener.LISTEN_SIGNAL_STRENGTHS);
            } catch (SecurityException ignored) { }
        }
        getActivity().registerReceiver(mBatteryInfoReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        mHandler.sendEmptyMessage(EVENT_UPDATE_STATS);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mPhoneRows) {
            mTelephonyManager.listen(mPhoneStateListener, PhoneStateListener.LISTEN_NONE);
        }
        getActivity().unregisterReceiver(mBatteryInfoReceiver);
        mHandler.removeMessages(EVENT_UPDATE_STATS);
    }

    /**
     * Removes the specified preference, if it exists.
     * @param key the key for the Preference item
     */
    private void removePreferenceFromScreen(String key) {
        Preference pref = findPreference(key);
        if (pref != null) {
            getPreferenceScreen().removePreference(pref);
        }
    }

    private void setSummaryText(String preference, String text) {
        if (TextUtils.isEmpty(text)) {
            text = sUnknown;
        }
        // some preferences may be missing
        if (findPreference(preference) != null) {
            findPreference(preference).setSummary(text);
        }
    }

    /** TelephonyManager.getNetworkTypeName() is hidden API, so the same names are listed here. */
    private static String networkTypeName(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_GPRS: return "GPRS";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "EDGE";
            case TelephonyManager.NETWORK_TYPE_UMTS: return "UMTS";
            case TelephonyManager.NETWORK_TYPE_HSDPA: return "HSDPA";
            case TelephonyManager.NETWORK_TYPE_HSUPA: return "HSUPA";
            case TelephonyManager.NETWORK_TYPE_HSPA: return "HSPA";
            case TelephonyManager.NETWORK_TYPE_CDMA: return "CDMA";
            case TelephonyManager.NETWORK_TYPE_EVDO_0: return "CDMA - EvDo rev. 0";
            case TelephonyManager.NETWORK_TYPE_EVDO_A: return "CDMA - EvDo rev. A";
            case TelephonyManager.NETWORK_TYPE_EVDO_B: return "CDMA - EvDo rev. B";
            case TelephonyManager.NETWORK_TYPE_1xRTT: return "CDMA - 1xRTT";
            case TelephonyManager.NETWORK_TYPE_LTE: return "LTE";
            case TelephonyManager.NETWORK_TYPE_EHRPD: return "CDMA - eHRPD";
            case TelephonyManager.NETWORK_TYPE_IDEN: return "iDEN";
            case TelephonyManager.NETWORK_TYPE_HSPAP: return "HSPA+";
            case 16: return "GSM";
            case 17: return "TD-SCDMA";
            case 18: return "IWLAN";
            case 19: return "LTE-CA";
            case 20: return "NR";
            default: return "UNKNOWN";
        }
    }

    private void updateNetworkType() {
        // Whether EDGE, UMTS, etc...
        String networktype = null;
        try {
            int type = mTelephonyManager.getNetworkType();
            if (TelephonyManager.NETWORK_TYPE_UNKNOWN != type) {
                networktype = networkTypeName(type);
            }
        } catch (SecurityException ignored) { }
        setSummaryText(KEY_NETWORK_TYPE, networktype);
    }

    private void updateDataState() {
        int state = mTelephonyManager.getDataState();
        String display = mRes.getString(R.string.radioInfo_unknown);

        switch (state) {
            case TelephonyManager.DATA_CONNECTED:
                display = mRes.getString(R.string.radioInfo_data_connected);
                break;
            case TelephonyManager.DATA_SUSPENDED:
                display = mRes.getString(R.string.radioInfo_data_suspended);
                break;
            case TelephonyManager.DATA_CONNECTING:
                display = mRes.getString(R.string.radioInfo_data_connecting);
                break;
            case TelephonyManager.DATA_DISCONNECTED:
                display = mRes.getString(R.string.radioInfo_data_disconnected);
                break;
        }

        setSummaryText(KEY_DATA_STATE, display);
    }

    private void updateServiceState(ServiceState serviceState) {
        int state = serviceState.getState();
        String display = mRes.getString(R.string.radioInfo_unknown);

        switch (state) {
            case ServiceState.STATE_IN_SERVICE:
                display = mRes.getString(R.string.radioInfo_service_in);
                break;
            case ServiceState.STATE_OUT_OF_SERVICE:
            case ServiceState.STATE_EMERGENCY_ONLY:
                display = mRes.getString(R.string.radioInfo_service_out);
                break;
            case ServiceState.STATE_POWER_OFF:
                display = mRes.getString(R.string.radioInfo_service_off);
                break;
        }

        setSummaryText(KEY_SERVICE_STATE, display);

        if (serviceState.getRoaming()) {
            setSummaryText(KEY_ROAMING_STATE, mRes.getString(R.string.radioInfo_roaming_in));
        } else {
            setSummaryText(KEY_ROAMING_STATE, mRes.getString(R.string.radioInfo_roaming_not));
        }
        setSummaryText(KEY_OPERATOR_NAME, serviceState.getOperatorAlphaLong());
    }

    /** AOSP reads dBm/ASU from an internal receiver; here the GSM ASU is used and dBm = 2 * asu - 113. */
    void updateSignalStrength(SignalStrength strength) {
        if (mSignalStrength != null) {
            int state = mServiceState == null ? ServiceState.STATE_IN_SERVICE : mServiceState.getState();
            Resources r = getResources();

            if ((ServiceState.STATE_OUT_OF_SERVICE == state) || (ServiceState.STATE_POWER_OFF == state)) {
                mSignalStrength.setSummary("0");
            }
            if (strength == null) return;

            int signalAsu = strength.getGsmSignalStrength();
            if (signalAsu == 99 || signalAsu < 0) signalAsu = 0;
            int signalDbm = signalAsu == 0 ? 0 : 2 * signalAsu - 113;

            mSignalStrength.setSummary(String.valueOf(signalDbm) + " "
                    + r.getString(R.string.radioInfo_display_dbm) + "   "
                    + String.valueOf(signalAsu) + " "
                    + r.getString(R.string.radioInfo_display_asu));
        }
    }

    private void setWifiStatus() {
        WifiManager wifiManager = (WifiManager) getActivity().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo wifiInfo = wifiManager.getConnectionInfo();

        Preference wifiMacAddressPref = findPreference(KEY_WIFI_MAC_ADDRESS);

        String macAddress = wifiInfo == null ? null : wifiInfo.getMacAddress();
        // Android 6+ returns a fixed fake address to apps, which is not the real one
        if ("02:00:00:00:00:00".equals(macAddress)) macAddress = null;
        wifiMacAddressPref.setSummary(!TextUtils.isEmpty(macAddress) ? macAddress
                : getString(R.string.status_unavailable));
    }

    private void setIpAddressStatus() {
        Preference ipAddressPref = findPreference(KEY_IP_ADDRESS);
        String ipAddress = getDefaultIpAddresses(getActivity());
        if (ipAddress != null) {
            ipAddressPref.setSummary(ipAddress);
        } else {
            ipAddressPref.setSummary(getString(R.string.status_unavailable));
        }
    }

    private void setBtStatus() {
        BluetoothAdapter bluetooth = BluetoothAdapter.getDefaultAdapter();
        Preference btAddressPref = findPreference(KEY_BT_ADDRESS);

        if (bluetooth == null) {
            // device doesn't support BT
            getPreferenceScreen().removePreference(btAddressPref);
        } else {
            String address = null;
            try {
                address = bluetooth.isEnabled() ? bluetooth.getAddress() : null;
            } catch (SecurityException ignored) { }
            if ("02:00:00:00:00:00".equals(address)) address = null; // hidden from apps since Android 6
            btAddressPref.setSummary(!TextUtils.isEmpty(address) ? address
                    : getString(R.string.status_unavailable));
        }
    }

    void updateTimes() {
        long ut = SystemClock.elapsedRealtime() / 1000;

        if (ut == 0) {
            ut = 1;
        }

        mUptime.setSummary(convert(ut));
    }

    private String pad(int n) {
        if (n >= 10) {
            return String.valueOf(n);
        } else {
            return "0" + String.valueOf(n);
        }
    }

    private String convert(long t) {
        int s = (int) (t % 60);
        int m = (int) ((t / 60) % 60);
        int h = (int) ((t / 3600));

        return h + ":" + pad(m) + ":" + pad(s);
    }

    // ---- helpers from AOSP Utils ----

    static String getBatteryPercentage(Intent batteryChangedIntent) {
        int level = batteryChangedIntent.getIntExtra("level", 0);
        int scale = batteryChangedIntent.getIntExtra("scale", 100);
        return String.valueOf(level * 100 / scale) + "%";
    }

    static String getBatteryStatus(Resources res, Intent batteryChangedIntent) {
        final Intent intent = batteryChangedIntent;

        int plugType = intent.getIntExtra("plugged", 0);
        int status = intent.getIntExtra("status", BatteryManager.BATTERY_STATUS_UNKNOWN);
        String statusString;
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
            statusString = res.getString(R.string.battery_info_status_charging);
            if (plugType > 0) {
                statusString = statusString + " " + res.getString(
                        (plugType == BatteryManager.BATTERY_PLUGGED_AC)
                                ? R.string.battery_info_status_charging_ac
                                : (plugType == BatteryManager.BATTERY_PLUGGED_USB)
                                ? R.string.battery_info_status_charging_usb
                                : R.string.battery_info_status_charging_wireless);
            }
        } else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) {
            statusString = res.getString(R.string.battery_info_status_discharging);
        } else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) {
            statusString = res.getString(R.string.battery_info_status_not_charging);
        } else if (status == BatteryManager.BATTERY_STATUS_FULL) {
            statusString = res.getString(R.string.battery_info_status_full);
        } else {
            statusString = res.getString(R.string.battery_info_status_unknown);
        }

        return statusString;
    }

    /** AOSP Utils.getDefaultIpAddresses: the addresses of the network in use, one per line. */
    static String getDefaultIpAddresses(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network network = cm.getActiveNetwork();
            if (network == null) return null;
            LinkProperties prop = cm.getLinkProperties(network);
            if (prop == null) return null;
            List<LinkAddress> addresses = prop.getLinkAddresses();
            StringBuilder addresses2 = new StringBuilder();
            for (LinkAddress la : addresses) {
                if (addresses2.length() > 0) addresses2.append("\n");
                addresses2.append(la.getAddress().getHostAddress());
            }
            return addresses2.length() == 0 ? null : addresses2.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
