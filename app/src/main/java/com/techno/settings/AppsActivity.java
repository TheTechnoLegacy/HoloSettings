package com.techno.settings;

import android.app.ActionBar;
import android.app.FragmentTransaction;
import android.app.ListActivity;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Apps list in the style of AOSP 4.4 ManageApplications: tabs, icon + name + size rows, Sort by size / name.
 * The "Running" tab can't be built (Android hides other apps' processes from normal apps), so there is a Disabled tab instead.
 * Sizes need "Usage access" (Android 8+).
 */
public class AppsActivity extends ListActivity {
    static class Item { String label, pkg; long size = -1; boolean system, updated, enabled; }

    private final List<Item> all = new ArrayList<Item>();
    private final List<Item> shown = new ArrayList<Item>();
    private int tab = 0;
    private boolean bySize = false, sizesStarted = false;
    private PackageManager pm;
    private Adapter adapter;

    private class TabL implements ActionBar.TabListener {
        final int index;
        TabL(int i) { index = i; }
        @Override public void onTabSelected(ActionBar.Tab t, FragmentTransaction ft) { tab = index; refill(); }
        @Override public void onTabUnselected(ActionBar.Tab t, FragmentTransaction ft) { }
        @Override public void onTabReselected(ActionBar.Tab t, FragmentTransaction ft) { }
    }

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        pm = getPackageManager();
        adapter = new Adapter();
        setListAdapter(adapter);
        ActionBar ab = getActionBar();
        if (ab != null) {
            ab.setDisplayHomeAsUpEnabled(true);
            ab.setNavigationMode(ActionBar.NAVIGATION_MODE_TABS);
            String[] names = {"Downloaded", "Disabled", "All"};
            for (int i = 0; i < names.length; i++) ab.addTab(ab.newTab().setText(names[i]).setTabListener(new TabL(i)));
        }
        setTitle("Apps");
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Item> tmp = new ArrayList<Item>();
                for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                    Item it = new Item();
                    it.label = String.valueOf(ai.loadLabel(pm));
                    it.pkg = ai.packageName;
                    it.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    it.updated = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                    it.enabled = ai.enabled;
                    tmp.add(it);
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() { all.addAll(tmp); refill(); loadSizes(); }
                });
            }
        }).start();
    }

    @Override protected void onResume() {
        super.onResume();
        loadSizes();
        invalidateOptionsMenu();
    }

    private boolean sizesAvailable() { return Build.VERSION.SDK_INT >= 26 && Perm.usageGranted(this); }

    private void loadSizes() {
        if (sizesStarted || all.isEmpty() || !sizesAvailable()) return;
        sizesStarted = true;
        final List<Item> copy = new ArrayList<Item>(all);
        final Context c = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                StorageStatsManager sm = (StorageStatsManager) c.getSystemService(Context.STORAGE_STATS_SERVICE);
                int n = 0;
                for (Item it : copy) {
                    try {
                        StorageStats st = sm.queryStatsForPackage(StorageManager.UUID_DEFAULT, it.pkg, Process.myUserHandle());
                        it.size = st.getAppBytes() + st.getDataBytes();
                    } catch (Exception ignored) { }
                    if (++n % 40 == 0) post();
                }
                post();
            }
            private void post() {
                runOnUiThread(new Runnable() { @Override public void run() { adapter.notifyDataSetChanged(); } });
            }
        }).start();
    }

    private void refill() {
        shown.clear();
        for (Item i : all) {
            boolean ok = tab == 2 || (tab == 0 && (!i.system || i.updated)) || (tab == 1 && !i.enabled);
            if (ok) shown.add(i);
        }
        Collections.sort(shown, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                if (bySize && a.size != b.size) return a.size < b.size ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        adapter.notifyDataSetChanged();
    }

    @Override public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "Sort by size");
        m.add(0, 2, 1, "Show sizes");
        return true;
    }

    @Override public boolean onPrepareOptionsMenu(Menu m) {
        m.findItem(1).setTitle(bySize ? "Sort by name" : "Sort by size");
        m.findItem(1).setVisible(sizesAvailable());
        m.findItem(2).setVisible(Build.VERSION.SDK_INT >= 26 && !Perm.usageGranted(this));
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        switch (mi.getItemId()) {
            case android.R.id.home: finish(); return true;
            case 1: bySize = !bySize; refill(); invalidateOptionsMenu(); return true;
            case 2: startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); return true;
        }
        return super.onOptionsItemSelected(mi);
    }

    @Override protected void onListItemClick(ListView l, View v, int pos, long id) {
        startActivity(new Intent(this, AppDetailsActivity.class).putExtra(AppDetailsActivity.EXTRA_PKG, shown.get(pos).pkg));
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(AppsActivity.this).inflate(R.layout.row_app, parent, false);
            Item it = shown.get(i);
            ((TextView) v.findViewById(R.id.name)).setText(it.label);
            TextView size = (TextView) v.findViewById(R.id.pkg);
            size.setText(it.size >= 0 ? Formatter.formatFileSize(AppsActivity.this, it.size) : "");
            size.setVisibility(it.size >= 0 ? View.VISIBLE : View.GONE);
            v.findViewById(R.id.disabled).setVisibility(it.enabled ? View.GONE : View.VISIBLE);
            ImageView iv = (ImageView) v.findViewById(R.id.icon);
            try { iv.setImageDrawable(pm.getApplicationIcon(it.pkg)); } catch (Exception e) { iv.setImageDrawable(null); }
            return v;
        }
    }
}
