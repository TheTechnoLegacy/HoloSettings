package com.techno.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.preference.Preference;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.widget.SeekBar;
import android.widget.Toast;

/** Slider preference. key "vol_<stream>" = volume of that AudioManager stream, key "bright" = screen brightness. */
public class SeekPreference extends Preference {
    public SeekPreference(Context c, AttributeSet a) {
        super(c, a);
        setLayoutResource(R.layout.pref_seek);
        setSelectable(false);
    }

    abstract static class Seek implements SeekBar.OnSeekBarChangeListener {
        public void onStartTrackingTouch(SeekBar s) { }
        public void onStopTrackingTouch(SeekBar s) { }
    }

    @Override protected void onBindView(View view) {
        super.onBindView(view);
        final SeekBar sb = (SeekBar) view.findViewById(R.id.seek);
        sb.setOnSeekBarChangeListener(null);
        final Context c = getContext();
        final String k = getKey();
        if (k.startsWith("vol_")) {
            final int st = Integer.parseInt(k.substring(4));
            final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            sb.setMax(am.getStreamMaxVolume(st));
            sb.setProgress(am.getStreamVolume(st));
            sb.setOnSeekBarChangeListener(new Seek() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (!user) return;
                    try { am.setStreamVolume(st, p, 0); }
                    catch (SecurityException e) { Toast.makeText(c, "Not allowed right now (Do Not Disturb?)", Toast.LENGTH_SHORT).show(); }
                }
            });
        } else if ("pointer".equals(k)) {
            final ContentResolver cr = c.getContentResolver();
            sb.setMax(14);
            sb.setProgress(Settings.System.getInt(cr, "pointer_speed", 0) + 7);
            sb.setOnSeekBarChangeListener(new Seek() {
                @Override public void onStartTrackingTouch(SeekBar s) { Perm.ensureWrite(c); }
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (user && Settings.System.canWrite(c)) Settings.System.putInt(cr, "pointer_speed", p - 7);
                }
            });
        } else {
            final ContentResolver cr = c.getContentResolver();
            sb.setMax(255);
            try { sb.setProgress(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS)); } catch (Exception ignored) { }
            sb.setOnSeekBarChangeListener(new Seek() {
                @Override public void onStartTrackingTouch(SeekBar s) {
                    if (!Settings.System.canWrite(c)) {
                        Toast.makeText(c, "Allow \"Modify system settings\" for this app", Toast.LENGTH_LONG).show();
                        c.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    }
                }
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (!user || !Settings.System.canWrite(c)) return;
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(p, 10));
                }
            });
        }
    }
}
