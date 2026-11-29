package com.techno.settings;

import android.app.Activity;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * App info, laid out like AOSP 4.4 InstalledAppDetails. A normal app can't force-stop, disable or clear other apps,
 * so those buttons open the system's own App info screen, where the real buttons are. Uninstall and the info are real.
 */
public class AppDetailsActivity extends Activity {
    public static final String EXTRA_PKG = "pkg";
    private String pkg;
    private PackageManager pm;

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        setContentView(R.layout.installed_app_details);
        setTitle("App info");
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        pkg = getIntent().getStringExtra(EXTRA_PKG);
        pm = getPackageManager();
        View.OnClickListener system = new View.OnClickListener() {
            @Override public void onClick(View v) { openSystem(true); }
        };
        for (int id : new int[]{R.id.btn_force_stop, R.id.btn_clear_data, R.id.btn_clear_cache, R.id.btn_clear_defaults})
            findViewById(id).setOnClickListener(system);
        findViewById(R.id.btn_notifications).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                        .putExtra("android.provider.extra.APP_PACKAGE", pkg);
                try { startActivity(i); } catch (Exception e) { openSystem(false); }
            }
        });
        findViewById(R.id.btn_usage_access).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        bind();
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        if (mi.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(mi);
    }

    private void openSystem(boolean explain) {
        if (explain) Toast.makeText(this, "Android only lets the system Settings app do this. Opening it\u2026", Toast.LENGTH_SHORT).show();
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }
        catch (Exception ignored) { }
    }

    private void bind() {
        PackageInfo pi;
        try { pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS); }
        catch (PackageManager.NameNotFoundException e) { finish(); return; } // uninstalled
        final ApplicationInfo ai = pi.applicationInfo;
        boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        boolean updated = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;

        ((ImageView) findViewById(R.id.app_icon)).setImageDrawable(ai.loadIcon(pm));
        ((TextView) findViewById(R.id.app_name)).setText(ai.loadLabel(pm));
        ((TextView) findViewById(R.id.app_version)).setText(pi.versionName == null ? "" : "version " + pi.versionName);

        Button un = (Button) findViewById(R.id.btn_uninstall);
        if (system && !updated) {
            un.setText(ai.enabled ? "Disable" : "Enable");
            un.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSystem(true); } });
        } else {
            un.setText(updated ? "Uninstall updates" : "Uninstall");
            un.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
                }
            });
        }

        // launch by default
        List<IntentFilter> f = new ArrayList<IntentFilter>();
        List<ComponentName> a = new ArrayList<ComponentName>();
        try { pm.getPreferredActivities(f, a, pkg); } catch (Exception ignored) { }
        ((TextView) findViewById(R.id.auto_launch)).setText(a.isEmpty() ? "No defaults set."
                : "You have chosen to launch this app by default for some actions.");
        findViewById(R.id.btn_clear_defaults).setEnabled(!a.isEmpty());

        // permissions
        Set<String> seen = new HashSet<String>();
        StringBuilder sb = new StringBuilder();
        if (pi.requestedPermissions != null) {
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                boolean granted = pi.requestedPermissionsFlags != null
                        && (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                if (!granted) continue;
                try {
                    PermissionInfo p = pm.getPermissionInfo(pi.requestedPermissions[i], 0);
                    String l = String.valueOf(p.loadLabel(pm));
                    if (!l.equals(p.name) && seen.add(l)) sb.append("\u2022 ").append(l).append('\n');
                } catch (Exception ignored) { }
            }
        }
        ((TextView) findViewById(R.id.permissions_text)).setText(sb.length() == 0
                ? "This application requires no permissions" : sb.toString().trim());

        sizes();
    }

    private void sizes() {
        final boolean granted = Build.VERSION.SDK_INT >= 26 && Perm.usageGranted(this);
        findViewById(R.id.btn_usage_access).setVisibility(Perm.usageGranted(this) ? View.GONE : View.VISIBLE);
        String na = "Unavailable";
        for (int id : new int[]{R.id.total_size_text, R.id.application_size_text, R.id.data_size_text, R.id.cache_size_text})
            ((TextView) findViewById(id)).setText(na);
        if (!granted) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    StorageStatsManager sm = (StorageStatsManager) getSystemService(Context.STORAGE_STATS_SERVICE);
                    StorageStats st = sm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle());
                    final long app = st.getAppBytes(), cache = st.getCacheBytes(), data = Math.max(0, st.getDataBytes() - cache);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            ((TextView) findViewById(R.id.total_size_text)).setText(Formatter.formatFileSize(AppDetailsActivity.this, app + data + cache));
                            ((TextView) findViewById(R.id.application_size_text)).setText(Formatter.formatFileSize(AppDetailsActivity.this, app));
                            ((TextView) findViewById(R.id.data_size_text)).setText(Formatter.formatFileSize(AppDetailsActivity.this, data));
                            ((TextView) findViewById(R.id.cache_size_text)).setText(Formatter.formatFileSize(AppDetailsActivity.this, cache));
                        }
                    });
                } catch (Exception ignored) { }
            }
        }).start();
    }

}
