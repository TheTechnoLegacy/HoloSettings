package com.techno.settings;

import android.app.AppOpsManager;
import android.app.DownloadManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.format.Formatter;
import java.io.File;

/**
 * Storage page laid out like AOSP 4.4 deviceinfo/Memory + StorageVolumePreferenceCategory:
 * usage bar, Total space, Available, Apps, Pictures/videos, Audio, Downloads, Cached data, Misc.
 * Apps and Cached data need "Usage access"; media needs the storage permission.
 */
public class StorageFragment extends PreferenceFragment {
    private static final String READ = "android.permission.READ_EXTERNAL_STORAGE";
    private UsageBarPreference bar;
    private StorageItemPreference total, avail, apps, dcim, music, downloads, cache, misc;
    private boolean measuring;

    private StorageItemPreference item(PreferenceCategory cat, String key, String title, int color) {
        StorageItemPreference p = new StorageItemPreference(getActivity(), title, color);
        p.setKey(key);
        cat.addPreference(p);
        return p;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Context c = getActivity();
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(c);
        setPreferenceScreen(ps);
        PreferenceCategory cat = new PreferenceCategory(c);
        cat.setTitle("Internal storage");
        ps.addPreference(cat);
        bar = new UsageBarPreference(c);
        cat.addPreference(bar);
        total = item(cat, "total", "Total space", 0);
        avail = item(cat, "avail", "Available", R.color.memory_avail);
        apps = item(cat, "apps", "Apps (app data & media content)", R.color.memory_apps_usage);
        dcim = item(cat, "dcim", "Pictures, videos", R.color.memory_dcim);
        music = item(cat, "music", "Audio (music, ringtones, podcasts, etc.)", R.color.memory_music);
        downloads = item(cat, "downloads", "Downloads", R.color.memory_downloads);
        cache = item(cat, "cache", "Cached data", R.color.memory_cache);
        misc = item(cat, "misc", "Misc.", R.color.memory_misc);
        total.setSelectable(false);
        avail.setSelectable(false);
        misc.setSelectable(false);
        Preference mgr = new Preference(c);
        mgr.setKey("manager");
        mgr.setTitle("Storage manager");
        mgr.setSummary("SD cards, USB drives and system storage tools");
        ps.addPreference(mgr);
    }

    @Override public void onStart() {
        super.onStart();
        if (!hasStoragePerm()) requestPermissions(new String[]{READ}, 1);
    }

    @Override public void onResume() {
        super.onResume();
        measure();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { measure(); }

    private boolean hasStoragePerm() {
        return getActivity().checkSelfPermission(READ) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean usageGranted() {
        Context c = getActivity();
        AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    private void measure() {
        if (measuring) return;
        measuring = true;
        final Context c = getActivity().getApplicationContext();
        final boolean perm = hasStoragePerm();
        final boolean usage = usageGranted() && Build.VERSION.SDK_INT >= 26;
        new Thread(new Runnable() {
            @Override public void run() {
                StatFs s = new StatFs(Environment.getDataDirectory().getPath());
                long t = s.getTotalBytes(), f = s.getAvailableBytes();
                long appsB = -1, cacheB = -1, mediaB = -1, audioB = -1, dlB = -1;
                StorageStatsManager sm = null;
                if (Build.VERSION.SDK_INT >= 26) {
                    sm = (StorageStatsManager) c.getSystemService(Context.STORAGE_STATS_SERVICE);
                    try {
                        t = sm.getTotalBytes(StorageManager.UUID_DEFAULT);
                        f = sm.getFreeBytes(StorageManager.UUID_DEFAULT);
                    } catch (Exception ignored) { }
                }
                if (perm) {
                    ContentResolver cr = c.getContentResolver();
                    mediaB = sum(cr, MediaStore.Images.Media.EXTERNAL_CONTENT_URI) + sum(cr, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
                    audioB = sum(cr, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
                    dlB = dirSize(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
                }
                if (usage && sm != null) {
                    long data = 0, ch = 0;
                    for (ApplicationInfo ai : c.getPackageManager().getInstalledApplications(0)) {
                        try {
                            StorageStats st = sm.queryStatsForPackage(StorageManager.UUID_DEFAULT, ai.packageName, Process.myUserHandle());
                            data += st.getAppBytes() + st.getDataBytes();
                            ch += st.getCacheBytes();
                        } catch (Exception ignored) { }
                    }
                    appsB = Math.max(0, data - ch);
                    cacheB = ch;
                }
                final long T = t, F = f, A = appsB, C = cacheB, M = mediaB, AU = audioB, D = dlB;
                if (getActivity() == null) { measuring = false; return; }
                getActivity().runOnUiThread(new Runnable() {
                    @Override public void run() { measuring = false; if (isAdded()) show(T, F, A, C, M, AU, D); }
                });
            }
        }).start();
    }

    private static long sum(ContentResolver cr, Uri uri) {
        long n = 0;
        Cursor cur = null;
        try {
            cur = cr.query(uri, new String[]{MediaStore.MediaColumns.SIZE}, null, null, null);
            if (cur != null) while (cur.moveToNext()) n += cur.getLong(0);
        } catch (Exception ignored) { }
        finally { if (cur != null) cur.close(); }
        return n;
    }

    private static long dirSize(File d) {
        long n = 0;
        File[] fs = d == null ? null : d.listFiles();
        if (fs == null) return 0;
        for (File f : fs) n += f.isDirectory() ? dirSize(f) : f.length();
        return n;
    }

    private void set(Preference p, long v, String missing) {
        p.setSummary(v < 0 ? missing : Formatter.formatFileSize(getActivity(), v));
    }

    private void show(long t, long f, long a, long ch, long m, long au, long d) {
        Context c = getActivity();
        total.setSummary(Formatter.formatFileSize(c, t));
        avail.setSummary(Formatter.formatFileSize(c, f));
        set(apps, a, "Tap to allow usage access");
        set(cache, ch, "Tap to allow usage access");
        set(dcim, m, "Tap to allow storage permission");
        set(music, au, "Tap to allow storage permission");
        set(downloads, d, "Tap to allow storage permission");
        long used = t - f;
        long known = Math.max(a, 0) + Math.max(ch, 0) + Math.max(m, 0) + Math.max(au, 0) + Math.max(d, 0);
        long misc_ = a >= 0 ? Math.max(0, used - known) : -1;
        set(misc, misc_, "Needs usage access");
        bar.clear();
        float tt = Math.max(t, 1);
        bar.addEntry(0, Math.max(a, 0) / tt, apps.color);
        bar.addEntry(1, Math.max(m, 0) / tt, dcim.color);
        bar.addEntry(2, Math.max(au, 0) / tt, music.color);
        bar.addEntry(3, Math.max(d, 0) / tt, downloads.color);
        bar.addEntry(4, Math.max(ch, 0) / tt, cache.color);
        bar.addEntry(5, Math.max(misc_, 0) / tt, misc.color);
        bar.commit();
    }

    private void go(Intent i) {
        try { startActivity(i); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if ("apps".equals(k)) {
            if (usageGranted()) go(new Intent(getActivity(), AppsActivity.class));
            else go(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            return true;
        }
        if ("cache".equals(k)) {
            if (usageGranted()) go(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
            else go(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            return true;
        }
        if ("dcim".equals(k) || "music".equals(k) || "downloads".equals(k)) {
            if (!hasStoragePerm()) { requestPermissions(new String[]{READ}, 1); return true; }
            if ("downloads".equals(k)) go(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            else go(new Intent(Intent.ACTION_VIEW).setType("dcim".equals(k) ? "image/*" : "audio/*"));
            return true;
        }
        if ("manager".equals(k)) { go(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); return true; }
        return super.onPreferenceTreeClick(ps, p);
    }
}
