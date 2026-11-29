package com.techno.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * In-app Developer options: Larp Android version, the mock rows for About phone, the Search button, the Android 4.4 theme switch, the crash log,
 * reset, and a link to the system's own Developer options.
 */
public class DeveloperFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    /** {key, title, hint}. Each one is a checkbox that opens a text dialog; the description is "Input which X to mock". */
    private static final String[][] MOCKS = {
            {"model", "phone model", "e.g. Nexus 4"},
            {"manufacturer", "manufacturer", "e.g. LGE"},
            {"build", "build number", "e.g. KRT16S"},
            {"kernel", "kernel version", "e.g. 3.4.0-perf-g1234567"},
            {"baseband", "baseband version", "e.g. M9615A-CEFWMAZM-2.0.1701.04"},
            {"patch", "security patch level", "e.g. 2013-12-01"},
    };

    private CheckBoxPreference larp, search, kitkat;
    private Preference crash;
    private final Map<CheckBoxPreference, String[]> mocks = new LinkedHashMap<CheckBoxPreference, String[]>();

    private Preference row(PreferenceScreen ps, String key, String title, String summary) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        p.setSummary(summary);
        ps.addPreference(p);
        return p;
    }

    private CheckBoxPreference box(PreferenceScreen ps, String key, String title, String summary) {
        CheckBoxPreference p = new CheckBoxPreference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        p.setSummary(summary);
        p.setPersistent(false);
        p.setOnPreferenceChangeListener(this);
        ps.addPreference(p);
        return p;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        PreferenceScreen ps = getPreferenceManager().createPreferenceScreen(getActivity());
        setPreferenceScreen(ps);

        kitkat = box(ps, "kitkat_settings", "Turn on Android 4.4's Settings", "Turns on the Android 4.4 Settings theme");
        larp = box(ps, "larp_android_version", "Larp Android version", "Select which Android version to larp");
        for (String[] m : MOCKS)
            mocks.put(box(ps, "mock_" + m[0], "Mock " + m[1], "Input which " + m[1] + " to mock"), m);
        search = box(ps, "add_search_button", "Add Search button", "Adds the Search button in ActionBar to make searching more quick");

        crash = row(ps, "view_crash_log", "View crash log", "");
        row(ps, "reset_mocks", "Reset all mocks", "Turn off Larp Android version and every mock, and forget the typed values");
        row(ps, "system_developer_options", "System developer options", "Opens only if Developer options are enabled on this device");
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        kitkat.setChecked(Larp.kitkat(c));
        larp.setChecked(Larp.enabled(c));
        for (Map.Entry<CheckBoxPreference, String[]> e : mocks.entrySet()) e.getKey().setChecked(Larp.mockOn(c, e.getValue()[0]));
        search.setChecked(Larp.searchEnabled(c));
        File f = new File(c.getExternalFilesDir(null), "crash.log");
        crash.setSummary(f.exists() && f.length() > 0 ? "Last crashes recorded by this app (" + (f.length() / 1024 + 1) + " KB)" : "No crashes recorded");
    }

    @Override public boolean onPreferenceChange(Preference p, Object newValue) {
        Context c = getActivity();
        boolean on = (Boolean) newValue;
        if (p == kitkat) {
            Larp.setKitkat(c, on); // also switches the launcher icon
            getActivity().recreate(); // re-applies the theme, so the action bar changes now; the menu is rebuilt on resume
            return true;
        }
        if (p == search) {
            Larp.setSearch(c, on);
            getActivity().invalidateOptionsMenu(); // show or hide the button right away
            return true;
        }
        if (p == larp) {
            if (on) { showVersionDialog(); return false; }
            Larp.set(c, false, null);
            return true;
        }
        String[] m = mocks.get(p);
        if (m != null) {
            if (on) { showTextDialog((CheckBoxPreference) p, m); return false; }
            Larp.setMock(c, m[0], false, null);
            return true;
        }
        return false;
    }

    /** Ticking Larp Android version opens the version list; the box only becomes ticked once a version is confirmed. */
    private void showVersionDialog() {
        final Context c = getActivity();
        String cur = Larp.version(c);
        int sel = 0;
        for (int i = 0; i < Larp.VERSIONS.length; i++) if (Larp.VERSIONS[i].equals(cur)) sel = i;
        final int[] chosen = {sel};
        new AlertDialog.Builder(c)
                .setTitle("Larp Android version")
                .setSingleChoiceItems(Larp.VERSIONS, sel, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { chosen[0] = which; }
                })
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Larp.set(c, true, Larp.VERSIONS[chosen[0]]);
                        larp.setChecked(true);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Ticking a mock opens a text field; the box only becomes ticked once something is typed and confirmed. */
    private void showTextDialog(final CheckBoxPreference box, final String[] m) {
        final Context c = getActivity();
        final EditText input = new EditText(c);
        input.setHint(m[2]);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(Larp.mockText(c, m[0]));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(c)
                .setTitle("Mock " + m[1])
                .setMessage("Input which " + m[1] + " to mock")
                .setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dlg, int w) {
                        String text = input.getText().toString().trim();
                        if (text.length() == 0) {
                            Toast.makeText(c, "Type a value first", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Larp.setMock(c, m[0], true, text);
                        box.setChecked(true);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        if ("view_crash_log".equals(k)) {
            startActivity(new Intent(getActivity(), CrashLogActivity.class));
            return true;
        }
        if ("reset_mocks".equals(k)) {
            new AlertDialog.Builder(getActivity()).setTitle("Reset all mocks")
                    .setMessage("Turn off Larp Android version and every mock, and forget the values you typed?")
                    .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            Larp.resetAll(getActivity());
                            onResume();
                            Toast.makeText(getActivity(), "All mocks reset", Toast.LENGTH_SHORT).show();
                        }
                    }).setNegativeButton(android.R.string.cancel, null).show();
            return true;
        }
        if ("system_developer_options".equals(k)) {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)); } catch (Exception ignored) { } }
            return true;
        }
        return super.onPreferenceTreeClick(ps, p);
    }
}
