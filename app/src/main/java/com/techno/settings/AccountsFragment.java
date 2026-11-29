package com.techno.settings;

import android.accounts.Account;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SyncAdapterType;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

/** The accounts of one type (e.g. Google), like AOSP 4.4 ManageAccountsSettings. Tap an account to see its sync items. */
public class AccountsFragment extends PreferenceFragment {
    private String type;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        type = getArguments() == null ? "" : getArguments().getString("type", "");
        setHasOptionsMenu(true);
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(c);
        setPreferenceScreen(ps);
        Account[] accounts = Accts.ofType(c, type);
        for (Account a : accounts) {
            Preference p = new Preference(c);
            p.setKey("acc:" + a.name);
            p.setTitle(a.name);
            p.setSummary(syncSummary(a));
            p.setIcon(Accts.icon(c, type));
            ps.addPreference(p);
        }
        if (accounts.length == 0) {
            Preference p = new Preference(c);
            p.setTitle("No accounts of this type");
            p.setSelectable(false);
            ps.addPreference(p);
        }
    }

    /** Same wording as AOSP: Sync is ON / OFF / ON for some items. */
    private String syncSummary(Account a) {
        try {
            if (!ContentResolver.getMasterSyncAutomatically()) return "Auto-sync is off";
            int total = 0, on = 0;
            for (SyncAdapterType t : ContentResolver.getSyncAdapterTypes()) {
                if (!t.accountType.equals(a.type) || !t.isUserVisible()) continue;
                total++;
                if (ContentResolver.getSyncAutomatically(a, t.authority)) on++;
            }
            return total == 0 || on == 0 ? "Sync is OFF" : on == total ? "Sync is ON" : "Sync is ON for some items";
        } catch (SecurityException e) {
            return "";
        }
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if (k != null && k.startsWith("acc:")) {
            Bundle args = new Bundle();
            args.putString("type", type);
            args.putString("name", k.substring(4));
            ((PreferenceActivity) getActivity()).startPreferencePanel(AccountSyncFragment.class.getName(), args, 0, k.substring(4), null, 0);
            return true;
        }
        return super.onPreferenceTreeClick(ps, p);
    }

    // ---------- menu: Auto-sync data, Add account ----------
    @Override public void onCreateOptionsMenu(Menu menu, MenuInflater inf) {
        menu.add(0, 1, 0, "Auto-sync data").setCheckable(true);
        menu.add(0, 2, 1, "Add account");
    }

    @Override public void onPrepareOptionsMenu(Menu menu) {
        try { menu.findItem(1).setChecked(ContentResolver.getMasterSyncAutomatically()); } catch (SecurityException ignored) { }
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        if (mi.getItemId() == 1) {
            try { ContentResolver.setMasterSyncAutomatically(!mi.isChecked()); } catch (SecurityException ignored) { }
            onResume();
            getActivity().invalidateOptionsMenu();
            return true;
        }
        if (mi.getItemId() == 2) {
            Intent i = new Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, new String[]{type});
            try { startActivity(i); }
            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_ADD_ACCOUNT)); } catch (Exception ignored) { } }
            return true;
        }
        return super.onOptionsItemSelected(mi);
    }
}
