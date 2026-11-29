package com.techno.settings;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bluetooth page in the layout of AOSP 4.4 BluetoothSettings: ON/OFF switch in the action bar, "Paired devices" and
 * "Available devices" categories, scan and pair. Per-device profile options and connecting audio profiles are
 * system-only; unpairing is tried and falls back to the system screen.
 */
public class BluetoothFragment extends PreferenceFragment {
    private static final String FINE = "android.permission.ACCESS_FINE_LOCATION";
    private BluetoothAdapter bt;
    private Switch sw;
    private boolean ignore;
    private Preference status;
    private PreferenceCategory paired, available;
    private final Map<String, BluetoothDevice> found = new LinkedHashMap<String, BluetoothDevice>();

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d != null && d.getBondState() != BluetoothDevice.BOND_BONDED) found.put(d.getAddress(), d);
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)) {
                syncSwitch();
                if (isOn()) { found.clear(); startScan(); } else found.clear();
            }
            refresh();
        }
    };

    private boolean isOn() {
        try { return bt != null && bt.isEnabled(); } catch (SecurityException e) { return false; }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setHasOptionsMenu(true);
        bt = BluetoothAdapter.getDefaultAdapter();
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(getActivity());
        setPreferenceScreen(ps);
        status = new Preference(getActivity());
        status.setKey("status");
        ps.addPreference(status);
        paired = new PreferenceCategory(getActivity());
        paired.setTitle("Paired devices");
        ps.addPreference(paired);
        available = new PreferenceCategory(getActivity());
        available.setTitle("Available devices");
        ps.addPreference(available);
    }

    @Override public void onStart() {
        super.onStart();
        if (bt == null) { refresh(); return; }
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_LOCAL_NAME_CHANGED);
        getActivity().registerReceiver(rx, f);
        if (getActivity().checkSelfPermission(FINE) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{FINE}, 1);
        else startScan();
        syncSwitch();
        refresh();
    }

    @Override public void onStop() {
        super.onStop();
        if (bt == null) return;
        try { getActivity().unregisterReceiver(rx); } catch (Exception ignored) { }
        try { if (bt.isDiscovering()) bt.cancelDiscovery(); } catch (SecurityException ignored) { }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { startScan(); }

    private void startScan() {
        try {
            if (isOn() && !bt.isDiscovering()) bt.startDiscovery();
        } catch (SecurityException ignored) { }
    }

    // ---------- action bar ----------
    @Override public void onCreateOptionsMenu(Menu menu, MenuInflater inf) {
        inf.inflate(R.menu.bluetooth, menu);
        sw = (Switch) menu.findItem(R.id.bt_switch).getActionView();
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (ignore || bt == null) return;
                boolean ok = false;
                try { ok = on ? bt.enable() : bt.disable(); } catch (Exception ignored) { }
                if (!ok) {
                    Toast.makeText(getActivity(), "Android blocked this. Use System Bluetooth settings in the menu.", Toast.LENGTH_LONG).show();
                    syncSwitch();
                }
            }
        });
        syncSwitch();
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        int id = mi.getItemId();
        if (id == R.id.bt_scan) {
            found.clear();
            try { if (bt != null) { bt.cancelDiscovery(); } } catch (SecurityException ignored) { }
            startScan();
            refresh();
            return true;
        }
        if (id == R.id.bt_rename) { rename(); return true; }
        if (id == R.id.bt_system) { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return true; }
        return super.onOptionsItemSelected(mi);
    }

    private void syncSwitch() {
        if (sw == null || bt == null) return;
        int st;
        try { st = bt.getState(); } catch (SecurityException e) { return; }
        ignore = true;
        sw.setChecked(st == BluetoothAdapter.STATE_ON || st == BluetoothAdapter.STATE_TURNING_ON);
        ignore = false;
    }

    // ---------- list ----------
    private static String nameOf(BluetoothDevice d) {
        String n = null;
        try { n = d.getName(); } catch (SecurityException ignored) { }
        return n == null || n.length() == 0 ? d.getAddress() : n;
    }

    private void refresh() {
        paired.removeAll();
        available.removeAll();
        if (bt == null) {
            status.setTitle("Bluetooth isn't available");
            status.setSummary("This device has no Bluetooth adapter.");
            status.setSelectable(false);
            return;
        }
        if (!isOn()) {
            status.setTitle("Bluetooth is off");
            status.setSummary("Turn it on with the switch above to see devices.");
            status.setSelectable(false);
            return;
        }
        String name = null;
        boolean visible = false;
        try { name = bt.getName(); visible = bt.getScanMode() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE; } catch (SecurityException ignored) { }
        status.setTitle(name == null ? "This phone" : name);
        status.setSummary(visible ? "Visible to all nearby Bluetooth devices" : "Only visible to paired devices. Tap to make visible.");
        status.setSelectable(!visible);

        List<BluetoothDevice> bonded = new ArrayList<BluetoothDevice>();
        try { bonded.addAll(bt.getBondedDevices()); } catch (SecurityException ignored) { }
        Collections.sort(bonded, new Comparator<BluetoothDevice>() {
            @Override public int compare(BluetoothDevice a, BluetoothDevice b2) { return nameOf(a).compareToIgnoreCase(nameOf(b2)); }
        });
        for (BluetoothDevice d : bonded) add(paired, d, "Paired");
        if (bonded.isEmpty()) hint(paired, "No paired devices");

        boolean scanning = false;
        try { scanning = bt.isDiscovering(); } catch (SecurityException ignored) { }
        available.setTitle(scanning ? "Available devices (searching\u2026)" : "Available devices");
        int n = 0;
        for (BluetoothDevice d : found.values()) {
            if (d.getBondState() == BluetoothDevice.BOND_BONDED) continue;
            add(available, d, d.getBondState() == BluetoothDevice.BOND_BONDING ? "Pairing\u2026" : "Tap to pair");
            n++;
        }
        if (n == 0) hint(available, scanning ? "Searching for nearby devices\u2026" : "No devices found. Use Scan in the menu.");
    }

    private void add(PreferenceCategory cat, BluetoothDevice d, String summary) {
        Preference p = new Preference(getActivity());
        p.setKey("dev:" + d.getAddress());
        p.setTitle(nameOf(d));
        p.setSummary(summary);
        p.setIcon(R.drawable.ic_settings_bluetooth2);
        cat.addPreference(p);
    }

    private void hint(PreferenceCategory cat, String text) {
        Preference p = new Preference(getActivity());
        p.setTitle(text);
        p.setSelectable(false);
        cat.addPreference(p);
    }

    // ---------- actions ----------
    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if ("status".equals(k)) {
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120));
            return true;
        }
        if (k != null && k.startsWith("dev:")) {
            final BluetoothDevice d = bt.getRemoteDevice(k.substring(4));
            if (d.getBondState() == BluetoothDevice.BOND_BONDED) {
                new AlertDialog.Builder(getActivity()).setTitle(nameOf(d))
                        .setPositiveButton("Unpair", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface x, int w) { unpair(d); }
                        }).setNegativeButton("Cancel", null).show();
            } else {
                boolean ok = false;
                try { ok = d.createBond(); } catch (SecurityException ignored) { }
                Toast.makeText(getActivity(), ok ? "Pairing with " + nameOf(d) + "\u2026" : "Couldn't start pairing", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        return super.onPreferenceTreeClick(ps, p);
    }

    private void unpair(BluetoothDevice d) {
        try {
            d.getClass().getMethod("removeBond").invoke(d);
        } catch (Exception e) {
            Toast.makeText(getActivity(), "Android only lets the system Settings app unpair. Opening it\u2026", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        }
    }

    private void rename() {
        if (!isOn()) { Toast.makeText(getActivity(), "Turn Bluetooth on first", Toast.LENGTH_SHORT).show(); return; }
        final EditText e = new EditText(getActivity());
        try { e.setText(bt.getName()); } catch (SecurityException ignored) { }
        e.setSingleLine(true);
        new AlertDialog.Builder(getActivity()).setTitle("Rename phone").setView(e)
                .setPositiveButton("Rename", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try { bt.setName(e.getText().toString().trim()); } catch (SecurityException ignored) { }
                        refresh();
                    }
                }).setNegativeButton("Cancel", null).show();
    }
}
