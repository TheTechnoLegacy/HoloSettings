package com.techno.settings;

import android.accounts.Account;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SyncAdapterType;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * One account's sync items (Calendar, Contacts, ...) like AOSP 4.4 AccountSyncSettings: a checkbox per item, Sync now.
 * Removing an account is system-only, so that menu item opens the system accounts screen.
 */
public class AccountSyncFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private Account account;
    private final List<String> authorities = new ArrayList<String>();

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Bundle a = getArguments();
        account = new Account(a == null ? "" : a.getString("name", ""), a == null ? "" : a.getString("type", ""));
        setHasOptionsMenu(true);
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        PackageManager pm = c.getPackageManager();
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(c);
        setPreferenceScreen(ps);
        authorities.clear();

        Preference info = new Preference(c);
        info.setTitle(account.name);
        info.setSummary(Accts.label(c, account.type));
        info.setIcon(Accts.icon(c, account.type));
        info.setSelectable(false);
        ps.addPreference(info);

        PreferenceCategory cat = new PreferenceCategory(c);
        cat.setTitle("Sync");
        ps.addPreference(cat);

        List<String[]> rows = new ArrayList<String[]>(); // {label, authority}
        try {
            for (SyncAdapterType t : ContentResolver.getSyncAdapterTypes()) {
                if (!t.accountType.equals(account.type) || !t.isUserVisible()) continue;
                String label = t.authority;
                ProviderInfo pi = pm.resolveContentProvider(t.authority, 0);
                if (pi != null) { CharSequence l = pi.loadLabel(pm); if (l != null) label = l.toString(); }
                rows.add(new String[]{label, t.authority});
            }
        } catch (SecurityException ignored) { }
        Collections.sort(rows, new Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); }
        });
        for (String[] r : rows) {
            CheckBoxPreference p = new CheckBoxPreference(c);
            p.setKey(r[1]);
            p.setTitle(r[0]);
            p.setPersistent(false);
            try {
                p.setChecked(ContentResolver.getSyncAutomatically(account, r[1]));
                p.setSummary(ContentResolver.isSyncActive(account, r[1]) ? "Syncing\u2026"
                        : ContentResolver.isSyncPending(account, r[1]) ? "Sync is pending" : "");
            } catch (SecurityException ignored) { }
            p.setOnPreferenceChangeListener(this);
            cat.addPreference(p);
            authorities.add(r[1]);
        }
        if (rows.isEmpty()) {
            Preference p = new Preference(c);
            p.setTitle("This account has nothing to sync");
            p.setSelectable(false);
            cat.addPreference(p);
        }
        try {
            if (!ContentResolver.getMasterSyncAutomatically()) {
                Preference note = new Preference(c);
                note.setSummary("Auto-sync data is off, so changes here only apply once it is turned on.");
                note.setSelectable(false);
                ps.addPreference(note);
            }
        } catch (SecurityException ignored) { }
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        String authority = p.getKey();
        try {
            if (ContentResolver.getIsSyncable(account, authority) < 0) ContentResolver.setIsSyncable(account, authority, 1);
            ContentResolver.setSyncAutomatically(account, authority, (Boolean) v);
            return true;
        } catch (SecurityException e) {
            Toast.makeText(getActivity(), "Android didn't allow that change", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    @Override public void onCreateOptionsMenu(Menu menu, MenuInflater inf) {
        menu.add(0, 1, 0, "Sync now");
        menu.add(0, 2, 1, "Remove account");
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        if (mi.getItemId() == 1) {
            int n = 0;
            for (String authority : authorities) {
                try {
                    if (!ContentResolver.getSyncAutomatically(account, authority)) continue;
                    Bundle extras = new Bundle();
                    extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                    extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
                    ContentResolver.requestSync(account, authority, extras);
                    n++;
                } catch (SecurityException ignored) { }
            }
            Toast.makeText(getActivity(), n == 0 ? "Nothing is switched on to sync" : "Syncing\u2026", Toast.LENGTH_SHORT).show();
            onResume();
            return true;
        }
        if (mi.getItemId() == 2) {
            Toast.makeText(getActivity(), "Android only lets the system Settings app remove accounts. Opening it\u2026", Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(Settings.ACTION_SYNC_SETTINGS)); } catch (Exception ignored) { }
            return true;
        }
        return super.onOptionsItemSelected(mi);
    }
}
