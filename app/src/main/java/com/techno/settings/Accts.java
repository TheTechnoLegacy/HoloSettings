package com.techno.settings;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AuthenticatorDescription;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Account helpers. Listing accounts needs the GET_ACCOUNTS permission. Because this app targets Android 7 (API 24),
 * Android 8+ keeps giving it the old, full account list; apps targeting API 26+ would only see accounts they own.
 */
final class Accts {
    private Accts() { }

    static final String PERM = "android.permission.GET_ACCOUNTS";

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission(PERM) == PackageManager.PERMISSION_GRANTED;
    }

    static Account[] all(Context c) {
        try { return AccountManager.get(c).getAccounts(); } catch (SecurityException e) { return new Account[0]; }
    }

    static Account[] ofType(Context c, String type) {
        try { return AccountManager.get(c).getAccountsByType(type); } catch (SecurityException e) { return new Account[0]; }
    }

    static AuthenticatorDescription desc(Context c, String type) {
        for (AuthenticatorDescription d : AccountManager.get(c).getAuthenticatorTypes()) if (d.type.equals(type)) return d;
        return null;
    }

    static CharSequence label(Context c, String type) {
        AuthenticatorDescription d = desc(c, type);
        if (d != null) {
            try {
                CharSequence l = c.getPackageManager().getText(d.packageName, d.labelId, null);
                if (l != null) return l;
            } catch (Exception ignored) { }
        }
        return type;
    }

    static Drawable icon(Context c, String type) {
        AuthenticatorDescription d = desc(c, type);
        if (d != null) {
            try { return c.getPackageManager().getDrawable(d.packageName, d.iconId, null); } catch (Exception ignored) { }
        }
        return null;
    }

    /** Account types that have at least one account, sorted by their label. */
    static List<String> typesWithAccounts(final Context c) {
        Set<String> s = new LinkedHashSet<String>();
        for (Account a : all(c)) s.add(a.type);
        List<String> out = new ArrayList<String>(s);
        Collections.sort(out, new Comparator<String>() {
            @Override public int compare(String a, String b) { return label(c, a).toString().compareToIgnoreCase(label(c, b).toString()); }
        });
        return out;
    }

    /** Changes whenever the permission or the account list changes. */
    static String signature(Context c) {
        StringBuilder sb = new StringBuilder().append(hasPermission(c)).append(':');
        for (Account a : all(c)) sb.append(a.type).append('|').append(a.name).append(';');
        return sb.toString();
    }
}
