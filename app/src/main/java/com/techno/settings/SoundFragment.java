package com.techno.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Vibrator;
import android.preference.CheckBoxPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;

/** Sound page. Structure, keys, titles and system-setting columns follow AOSP 4.4 SoundSettings + sound_settings.xml. */
public class SoundFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private static final String KEY_VIBRATE = "vibrate_when_ringing", KEY_DTMF = "dtmf_tone",
            KEY_EFFECTS = "sound_effects", KEY_LOCK = "lock_sounds", KEY_HAPTIC = "haptic_feedback",
            KEY_RINGTONE = "ringtone", KEY_NOTIF = "notification_sound", KEY_FX = "musicfx";
    private final Handler handler = new Handler();

    private void rm(String key) {
        Preference p = findPreference(key);
        if (p != null) getPreferenceScreen().removePreference(p);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        addPreferencesFromResource(R.xml.sound_settings);
        Context c = getActivity();
        PackageManager pm = c.getPackageManager();
        boolean phone = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        Vibrator vib = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        boolean hasVib = vib != null && vib.hasVibrator();
        if (!phone) { rm("category_calls_and_notification"); rm(KEY_RINGTONE); rm(KEY_VIBRATE); rm(KEY_DTMF); }
        if (!hasVib) { rm(KEY_VIBRATE); rm(KEY_HAPTIC); }
        if (pm.resolveActivity(new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), 0) == null) rm(KEY_FX);
        Preference r = findPreference(KEY_RINGTONE);
        if (r != null) r.setOnPreferenceChangeListener(this);
        Preference n = findPreference(KEY_NOTIF);
        if (n != null) n.setOnPreferenceChangeListener(this);
    }

    @Override public void onResume() {
        super.onResume();
        ContentResolver cr = getActivity().getContentResolver();
        check(KEY_VIBRATE, cr, Settings.System.VIBRATE_WHEN_RINGING, 0);
        check(KEY_DTMF, cr, Settings.System.DTMF_TONE_WHEN_DIALING, 1);
        check(KEY_EFFECTS, cr, Settings.System.SOUND_EFFECTS_ENABLED, 1);
        check(KEY_LOCK, cr, "lockscreen_sounds_enabled", 1);
        check(KEY_HAPTIC, cr, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1);
        updateRingtones();
    }

    private void check(String key, ContentResolver cr, String col, int def) {
        CheckBoxPreference p = (CheckBoxPreference) findPreference(key);
        if (p != null) p.setChecked(Settings.System.getInt(cr, col, def) != 0);
    }

    private void updateRingtones() {
        name(KEY_RINGTONE, RingtoneManager.TYPE_RINGTONE);
        name(KEY_NOTIF, RingtoneManager.TYPE_NOTIFICATION);
    }

    private void name(String key, int type) {
        Preference p = findPreference(key);
        if (p == null) return;
        Context c = getActivity();
        String s = "Silent";
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(c, type);
            if (u != null) {
                Ringtone r = RingtoneManager.getRingtone(c, u);
                if (r != null) s = r.getTitle(c);
            }
        } catch (Exception ignored) { }
        p.setSummary(s);
    }

    /** Called before the new ringtone is saved; refresh the summary right after the save. */
    @Override public boolean onPreferenceChange(Preference p, Object v) {
        handler.postDelayed(new Runnable() {
            @Override public void run() { if (isAdded()) updateRingtones(); }
        }, 300);
        return true;
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        String k = p.getKey();
        String col = null;
        int def = 1;
        if (KEY_VIBRATE.equals(k)) { col = Settings.System.VIBRATE_WHEN_RINGING; def = 0; }
        else if (KEY_DTMF.equals(k)) col = Settings.System.DTMF_TONE_WHEN_DIALING;
        else if (KEY_EFFECTS.equals(k)) col = Settings.System.SOUND_EFFECTS_ENABLED;
        else if (KEY_LOCK.equals(k)) col = "lockscreen_sounds_enabled";
        else if (KEY_HAPTIC.equals(k)) col = Settings.System.HAPTIC_FEEDBACK_ENABLED;
        if (col != null && p instanceof CheckBoxPreference) {
            CheckBoxPreference cb = (CheckBoxPreference) p;
            boolean on = cb.isChecked();
            if (!Perm.ensureWrite(getActivity())) { cb.setChecked(!on); return true; }
            Settings.System.putInt(getActivity().getContentResolver(), col, on ? 1 : 0);
            return true;
        }
        if (KEY_FX.equals(k)) {
            try { startActivity(new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)); } catch (Exception ignored) { }
            return true;
        }
        return super.onPreferenceTreeClick(ps, p);
    }
}
