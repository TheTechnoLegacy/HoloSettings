package com.techno.settings;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Language &amp; input, in the order of AOSP 4.4 language_settings.xml. Normal apps can't change the system language or
 * enable/disable keyboards, so those rows open the system screens; the rest shows and launches real data.
 */
public class LanguageFragment extends PreferenceFragment {
    private PreferenceScreen ps;
    private PreferenceCategory kbCat;
    private final List<InputMethodInfo> imes = new ArrayList<InputMethodInfo>();
    private Preference language, defaultIme;

    private boolean resolves(Intent i) {
        return getActivity().getPackageManager().resolveActivity(i, 0) != null;
    }

    private Preference row(PreferenceScreen parent, PreferenceCategory cat, String key, String title, String summary) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        if (summary != null) p.setSummary(summary);
        if (cat != null) cat.addPreference(p); else parent.addPreference(p);
        return p;
    }

    private PreferenceCategory category(String title) {
        PreferenceCategory c = new PreferenceCategory(getActivity());
        c.setTitle(title);
        ps.addPreference(c);
        return c;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Context c = getActivity();
        ps = getPreferenceManager().createPreferenceScreen(c);
        setPreferenceScreen(ps);

        language = row(ps, null, "phone_language", "Language", null);
        if (resolves(new Intent("android.settings.SPELL_CHECKER_SETTINGS"))) row(ps, null, "act:android.settings.SPELL_CHECKER_SETTINGS", "Spell checker", null);
        if (resolves(new Intent("android.settings.USER_DICTIONARY_SETTINGS"))) row(ps, null, "act:android.settings.USER_DICTIONARY_SETTINGS", "Personal dictionary", null);

        kbCat = category("Keyboard & input methods");

        boolean kb = false, ptr = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            int src = d.getSources();
            if ((src & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
                    && d.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC) kb = true;
            if ((src & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                    || (src & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD) ptr = true;
        }
        if (kb && resolves(new Intent("android.settings.HARD_KEYBOARD_SETTINGS"))) {
            PreferenceCategory hk = category("Physical keyboard");
            row(ps, hk, "act:android.settings.HARD_KEYBOARD_SETTINGS", "Keyboard layout", null);
        }
        PreferenceCategory speech = null;
        if (resolves(new Intent("com.android.settings.TTS_SETTINGS"))) {
            speech = category("Speech");
            row(ps, speech, "act:com.android.settings.TTS_SETTINGS", "Text-to-speech output", null);
        }
        if (ptr) {
            PreferenceCategory pc = category("Mouse/trackpad");
            SeekPreference sp = new SeekPreference(c, null);
            sp.setKey("pointer");
            sp.setTitle("Pointer speed");
            pc.addPreference(sp);
        }
    }

    @Override public void onResume() {
        super.onResume();
        Locale l = Locale.getDefault();
        language.setSummary(l.getDisplayName(l));
        buildKeyboards();
    }

    private void buildKeyboards() {
        Context c = getActivity();
        PackageManager pm = c.getPackageManager();
        InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
        kbCat.removeAll();
        imes.clear();
        String def = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        String defName = "None";
        List<InputMethodInfo> enabled = imm.getEnabledInputMethodList();
        for (InputMethodInfo i : enabled) {
            imes.add(i);
            if (i.getId().equals(def)) defName = String.valueOf(i.loadLabel(pm));
        }
        defaultIme = row(ps, kbCat, "default_ime", "Default", defName);
        for (int n = 0; n < imes.size(); n++) {
            InputMethodInfo i = imes.get(n);
            Preference p = row(ps, kbCat, "ime:" + n, String.valueOf(i.loadLabel(pm)), null);
            boolean has = i.getSettingsActivity() != null && i.getSettingsActivity().length() > 0;
            p.setSummary(has ? "Settings" : null);
            p.setSelectable(has);
            p.setIcon(i.loadIcon(pm));
        }
        row(ps, kbCat, "act:" + Settings.ACTION_INPUT_METHOD_SETTINGS, "Set up input methods", "Turn keyboards on or off");
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen s, Preference p) {
        String k = p.getKey();
        if (k == null) return super.onPreferenceTreeClick(s, p);
        try {
            if (k.equals("phone_language")) { startActivity(new Intent(Settings.ACTION_LOCALE_SETTINGS)); return true; }
            if (k.equals("default_ime")) {
                ((InputMethodManager) getActivity().getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
                return true;
            }
            if (k.startsWith("ime:")) {
                InputMethodInfo i = imes.get(Integer.parseInt(k.substring(4)));
                startActivity(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(i.getPackageName(), i.getSettingsActivity())));
                return true;
            }
            if (k.startsWith("act:")) { startActivity(new Intent(k.substring(4))); return true; }
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
            return true;
        }
        return super.onPreferenceTreeClick(s, p);
    }
}
