package com.techno.settings;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Battery page laid out like AOSP 4.4 PowerUsageSummary: "level - status" row, history chart, then a list of apps with
 * percentage bars. Normal apps can't read the system's per-app power figures, so the list shows screen time instead,
 * and the history is sampled by this app (BatteryLogJob).
 */
public class BatteryFragment extends PreferenceFragment {
    private static final int JOB_ID = 1001;
    private Preference status;
    private PreferenceCategory usageCat, infoCat;
    private BatteryChartPreference chart;

    static class Item { String label, pkg; long ms; Drawable icon; }

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            BatteryLog.record(c);
            updateStatus(i);
            chart.notifyChanged2();
        }
    };

    private Preference info(PreferenceCategory cat, String key, String title) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        p.setSelectable(false);
        cat.addPreference(p);
        return p;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setHasOptionsMenu(true);
        Context c = getActivity();
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(c);
        setPreferenceScreen(ps);

        status = new Preference(c);
        status.setSelectable(false);
        status.setOrder(0);
        ps.addPreference(status);
        chart = new BatteryChartPreference(c);
        ps.addPreference(chart);

        usageCat = new PreferenceCategory(c);
        usageCat.setTitle("Screen time since unplugged");
        ps.addPreference(usageCat);

        infoCat = new PreferenceCategory(c);
        infoCat.setTitle("Battery information");
        ps.addPreference(infoCat);
        info(infoCat, "health", "Health");
        info(infoCat, "power", "Power source");
        info(infoCat, "temp", "Temperature");
        info(infoCat, "volt", "Voltage");
        info(infoCat, "tech", "Technology");
        info(infoCat, "current", "Current");

        Preference sys = new Preference(c);
        sys.setKey("system");
        sys.setTitle("System battery usage");
        sys.setSummary("Per-app power use from Android");
        ps.addPreference(sys);
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        schedule(c);
        BatteryLog.record(c);
        Intent i = c.registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i != null) updateStatus(i);
        loadUsage();
    }

    @Override public void onPause() {
        super.onPause();
        try { getActivity().unregisterReceiver(rx); } catch (Exception ignored) { }
    }

    @Override public void onCreateOptionsMenu(Menu m, MenuInflater inf) {
        m.add(0, 1, 0, "Refresh").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        if (mi.getItemId() == 1) { BatteryLog.record(getActivity()); loadUsage(); chart.notifyChanged2(); return true; }
        return super.onOptionsItemSelected(mi);
    }

    private void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (JobInfo ji : js.getAllPendingJobs()) if (ji.getId() == JOB_ID) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, BatteryLogJob.class))
                    .setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
        } catch (Exception ignored) { }
    }

    private static String statusText(Intent i) {
        int s = i.getIntExtra("status", 1), p = i.getIntExtra("plugged", 0);
        String t;
        switch (s) {
            case 2: t = "Charging"; break;
            case 3: t = "Discharging"; break;
            case 4: t = "Not charging"; break;
            case 5: t = "Full"; break;
            default: t = "Unknown";
        }
        if ((s == 2 || s == 5) && p != 0) t += (p & 1) != 0 ? " (AC)" : (p & 2) != 0 ? " (USB)" : " (wireless)";
        return t;
    }

    private void set(String key, CharSequence s) {
        Preference p = findPreference(key);
        if (p != null) p.setSummary(s);
    }

    private void updateStatus(Intent i) {
        int lvl = i.getIntExtra("level", 0) * 100 / Math.max(i.getIntExtra("scale", 100), 1);
        status.setTitle(lvl + "% - " + statusText(i));
        int p = i.getIntExtra("plugged", 0);
        set("power", p == 0 ? "Unplugged" : (p & 1) != 0 ? "AC" : (p & 2) != 0 ? "USB" : "Wireless");
        String[] health = {"Unknown", "Unknown", "Good", "Overheat", "Dead", "Over voltage", "Failure", "Cold"};
        int h = i.getIntExtra("health", 1);
        set("health", health[h >= 0 && h < health.length ? h : 1]);
        set("temp", (i.getIntExtra("temperature", 0) / 10f) + " \u00B0C");
        set("volt", i.getIntExtra("voltage", 0) + " mV");
        String tech = i.getStringExtra("technology");
        set("tech", tech == null || tech.length() == 0 ? "Unknown" : tech);
        Preference cur = findPreference("current");
        long ua = 0;
        try { ua = ((BatteryManager) getActivity().getSystemService(Context.BATTERY_SERVICE)).getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW); } catch (Exception ignored) { }
        if (cur != null) {
            if (ua == 0 || ua == Long.MIN_VALUE) infoCat.removePreference(cur);
            else cur.setSummary(Math.abs(ua) / 1000 + " mA");
        }
    }

    // ---------- app list ----------
    private void loadUsage() {
        final Context c = getActivity().getApplicationContext();
        final boolean granted = Perm.usageGranted(c);
        final long now = System.currentTimeMillis();
        long unplug = BatteryLog.lastUnplug(BatteryLog.load(c));
        final long since = unplug > 0 ? unplug : now - 24L * 3600 * 1000;
        final boolean fromUnplug = unplug > 0;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Item> out = new ArrayList<Item>();
                if (granted) {
                    PackageManager pm = c.getPackageManager();
                    UsageStatsManager um = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
                    Map<String, UsageStats> m = um.queryAndAggregateUsageStats(since, now);
                    for (UsageStats u : m.values()) {
                        if (u.getTotalTimeInForeground() <= 0) continue;
                        Item it = new Item();
                        it.pkg = u.getPackageName();
                        it.ms = u.getTotalTimeInForeground();
                        try {
                            it.label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(it.pkg, 0)));
                            it.icon = pm.getApplicationIcon(it.pkg);
                        } catch (Exception e) { continue; }
                        out.add(it);
                    }
                    Collections.sort(out, new Comparator<Item>() {
                        @Override public int compare(Item a, Item b) { return Long.compare(b.ms, a.ms); }
                    });
                }
                if (getActivity() == null) return;
                getActivity().runOnUiThread(new Runnable() {
                    @Override public void run() { if (isAdded()) fill(out, granted, fromUnplug); }
                });
            }
        }).start();
    }

    private void fill(List<Item> items, boolean granted, boolean fromUnplug) {
        Context c = getActivity();
        usageCat.removeAll();
        usageCat.setTitle(fromUnplug ? "Screen time since unplugged" : "Screen time, last 24 hours");
        if (!granted) {
            Preference p = new Preference(c);
            p.setKey("grant");
            p.setTitle("Allow usage access");
            p.setSummary("Needed to list which apps were used. Tap to open the setting.");
            usageCat.addPreference(p);
        } else if (items.isEmpty()) {
            Preference p = new Preference(c);
            p.setTitle("No app usage recorded yet");
            p.setSelectable(false);
            usageCat.addPreference(p);
        } else {
            long total = 0, max = 1;
            for (Item it : items) { total += it.ms; max = Math.max(max, it.ms); }
            int n = 0;
            for (Item it : items) {
                if (n++ >= 10) break;
                UsagePreference p = new UsagePreference(c);
                p.setKey("app:" + it.pkg);
                p.setTitle(it.label);
                p.setIcon(it.icon);
                p.setPercent(it.ms * 100.0 / max, it.ms * 100.0 / total);
                usageCat.addPreference(p);
            }
        }
        Preference note = new Preference(c);
        note.setSelectable(false);
        note.setSummary("These bars show screen time, not power. Android doesn't give normal apps per-app battery drain.");
        usageCat.addPreference(note);
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if (k != null) {
            if (k.startsWith("app:")) {
                go(new Intent(getActivity(), AppDetailsActivity.class).putExtra(AppDetailsActivity.EXTRA_PKG, k.substring(4)));
                return true;
            }
            if (k.equals("grant")) { go(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); return true; }
            if (k.equals("system")) { go(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY)); return true; }
        }
        return super.onPreferenceTreeClick(ps, p);
    }

    private void go(Intent i) {
        try { startActivity(i); }
        catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { } }
    }
}
