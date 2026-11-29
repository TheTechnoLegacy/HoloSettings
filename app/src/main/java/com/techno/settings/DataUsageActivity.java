package com.techno.settings;

import android.app.ActionBar;
import android.app.AlertDialog;
import android.app.FragmentTransaction;
import android.app.ListActivity;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Data usage after AOSP 4.4 DataUsageSummary: Mobile / Wi-Fi tabs, billing-cycle picker, per-day chart, apps by usage.
 * Usage is read with NetworkStatsManager (needs Usage access). Setting a data limit or warning is system-only,
 * so the menu links to the system Data usage screen for that.
 */
public class DataUsageActivity extends ListActivity {
    static class Row { int uid; String label, pkg; Drawable icon; long bytes; }

    private static final long DAY = 24L * 3600 * 1000;
    private static final String PHONE = "android.permission.READ_PHONE_STATE";
    private final List<Row> rows = new ArrayList<Row>();
    private int tab = 0;
    private int cycleDay;
    private View header;
    private Adapter adapter;
    private PackageManager pm;
    private long maxBytes = 1;

    private class TabL implements ActionBar.TabListener {
        final int index;
        TabL(int i) { index = i; }
        @Override public void onTabSelected(ActionBar.Tab t, FragmentTransaction ft) { tab = index; load(); }
        @Override public void onTabUnselected(ActionBar.Tab t, FragmentTransaction ft) { }
        @Override public void onTabReselected(ActionBar.Tab t, FragmentTransaction ft) { }
    }

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        pm = getPackageManager();
        cycleDay = getSharedPreferences("datausage", MODE_PRIVATE).getInt("cycle_day", 1);
        header = LayoutInflater.from(this).inflate(R.layout.data_usage_header, null);
        getListView().addHeaderView(header, null, false);
        adapter = new Adapter();
        setListAdapter(adapter);
        header.findViewById(R.id.cycle_text).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickCycle(); }
        });
        header.findViewById(R.id.btn_usage_access).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
        });
        setTitle("Data usage");
        ActionBar ab = getActionBar();
        if (ab != null) {
            ab.setDisplayHomeAsUpEnabled(true);
            ab.setNavigationMode(ActionBar.NAVIGATION_MODE_TABS);
            ab.addTab(ab.newTab().setText("Mobile").setTabListener(new TabL(0)));
            ab.addTab(ab.newTab().setText("Wi\u2011Fi").setTabListener(new TabL(1)));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        load();
    }

    // ---------- billing cycle ----------
    private long[] cycle() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.get(Calendar.DAY_OF_MONTH) < cycleDay) c.add(Calendar.MONTH, -1);
        c.set(Calendar.DAY_OF_MONTH, cycleDay);
        long start = c.getTimeInMillis();
        c.add(Calendar.MONTH, 1);
        return new long[]{start, c.getTimeInMillis()};
    }

    private void pickCycle() {
        String[] items = new String[28];
        for (int i = 0; i < 28; i++) items[i] = "Day " + (i + 1) + " of the month";
        new AlertDialog.Builder(this).setTitle("Change cycle\u2026")
                .setSingleChoiceItems(items, cycleDay - 1, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        cycleDay = which + 1;
                        getSharedPreferences("datausage", MODE_PRIVATE).edit().putInt("cycle_day", cycleDay).apply();
                        d.dismiss();
                        load();
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    // ---------- data ----------
    private String subscriber() {
        if (tab != 0 || Build.VERSION.SDK_INT >= 29) return null;
        if (checkSelfPermission(PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{PHONE}, 1);
            return null;
        }
        try { return ((TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE)).getSubscriberId(); }
        catch (Exception e) { return null; }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { load(); }

    private void load() {
        if (header == null) return;
        final long[] cy = cycle();
        ((TextView) header.findViewById(R.id.cycle_text)).setText(DateUtils.formatDateRange(this, cy[0], cy[1] - 1, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH));
        final boolean granted = Perm.usageGranted(this);
        header.findViewById(R.id.btn_usage_access).setVisibility(granted ? View.GONE : View.VISIBLE);
        ((TextView) header.findViewById(R.id.total_label)).setText(tab == 0 ? "Mobile data used this cycle" : "Wi\u2011Fi data used this cycle");
        if (!granted) { rows.clear(); adapter.notifyDataSetChanged(); ((TextView) header.findViewById(R.id.total_text)).setText(""); return; }
        final String sub = subscriber();
        final int type = tab == 0 ? ConnectivityManager.TYPE_MOBILE : ConnectivityManager.TYPE_WIFI;
        final int mytab = tab;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Row> out = new ArrayList<Row>();
                long total = 0;
                final long[] daily = new long[(int) Math.min(31, (cy[1] - cy[0]) / DAY)];
                try {
                    NetworkStatsManager nsm = (NetworkStatsManager) getSystemService(Context.NETWORK_STATS_SERVICE);
                    Map<Integer, Long> per = new HashMap<Integer, Long>();
                    NetworkStats ns = nsm.querySummary(type, sub, cy[0], cy[1]);
                    NetworkStats.Bucket bk = new NetworkStats.Bucket();
                    while (ns.hasNextBucket()) {
                        ns.getNextBucket(bk);
                        long v = bk.getRxBytes() + bk.getTxBytes();
                        Long old = per.get(bk.getUid());
                        per.put(bk.getUid(), (old == null ? 0 : old) + v);
                        total += v;
                    }
                    ns.close();
                    long now = System.currentTimeMillis();
                    for (int i = 0; i < daily.length; i++) {
                        long t0 = cy[0] + i * DAY;
                        if (t0 > now) break;
                        NetworkStats.Bucket day = nsm.querySummaryForDevice(type, sub, t0, t0 + DAY);
                        daily[i] = day.getRxBytes() + day.getTxBytes();
                    }
                    for (Map.Entry<Integer, Long> e : per.entrySet()) {
                        if (e.getValue() <= 0) continue;
                        out.add(describe(e.getKey(), e.getValue()));
                    }
                } catch (Exception ignored) { }
                Collections.sort(out, new Comparator<Row>() {
                    @Override public int compare(Row a, Row b) { return Long.compare(b.bytes, a.bytes); }
                });
                final long T = total;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (mytab != tab) return;
                        rows.clear(); rows.addAll(out);
                        maxBytes = rows.isEmpty() ? 1 : Math.max(1, rows.get(0).bytes);
                        ((TextView) header.findViewById(R.id.total_text)).setText(Formatter.formatFileSize(DataUsageActivity.this, T));
                        ((DataChartView) header.findViewById(R.id.chart)).setData(daily, mytab == 0 ? 0xFF33B5E5 : 0xFF99CC00);
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        }).start();
    }

    private Row describe(int uid, long bytes) {
        Row r = new Row();
        r.uid = uid;
        r.bytes = bytes;
        if (uid == -4) r.label = "Removed apps";
        else if (uid == -5) r.label = "Tethering hotspot";
        else {
            String[] pk = uid >= 0 ? pm.getPackagesForUid(uid) : null;
            if (pk != null && pk.length > 0) {
                try {
                    r.pkg = pk[0];
                    r.label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pk[0], 0)));
                    r.icon = pm.getApplicationIcon(pk[0]);
                } catch (Exception e) { r.label = pk[0]; }
            } else r.label = uid < 10000 ? "Android OS" : "UID " + uid;
        }
        return r;
    }

    // ---------- menu / list ----------
    @Override public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "Change cycle\u2026");
        m.add(0, 2, 1, "Mobile data, roaming & limits");
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        switch (mi.getItemId()) {
            case android.R.id.home: finish(); return true;
            case 1: pickCycle(); return true;
            case 2:
                try { startActivity(new Intent("android.settings.DATA_USAGE_SETTINGS")); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                return true;
        }
        return super.onOptionsItemSelected(mi);
    }

    @Override protected void onListItemClick(ListView l, View v, int pos, long id) {
        int i = pos - l.getHeaderViewsCount();
        if (i >= 0 && i < rows.size() && rows.get(i).pkg != null)
            startActivity(new Intent(this, AppDetailsActivity.class).putExtra(AppDetailsActivity.EXTRA_PKG, rows.get(i).pkg));
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup p) {
            if (v == null) v = LayoutInflater.from(DataUsageActivity.this).inflate(R.layout.row_power_gauge, p, false);
            Row r = rows.get(i);
            ((TextView) v.findViewById(android.R.id.title)).setText(r.label);
            ImageView ic = (ImageView) v.findViewById(android.R.id.icon);
            ic.setImageDrawable(r.icon);
            ic.setVisibility(r.icon == null ? View.INVISIBLE : View.VISIBLE);
            ((ProgressBar) v.findViewById(R.id.bar)).setProgress((int) (r.bytes * 100 / maxBytes));
            ((TextView) v.findViewById(R.id.pct)).setText(Formatter.formatShortFileSize(DataUsageActivity.this, r.bytes));
            return v;
        }
    }
}
