package com.techno.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.preference.DialogPreference;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Toast;

/** "Volumes" dialog in the layout of AOSP RingerVolumePreference: media, ringtone, notification, alarm sliders with mute buttons. */
public class VolumesPreference extends DialogPreference {
    private final Handler handler = new Handler();
    private Ringtone sample;
    private final Runnable stopSample = new Runnable() {
        @Override public void run() { if (sample != null) { sample.stop(); sample = null; } }
    };

    public VolumesPreference(Context c, AttributeSet a) {
        super(c, a);
        setDialogLayoutResource(R.layout.dialog_volumes);
        setPositiveButtonText(android.R.string.ok);
        setNegativeButtonText(null);
    }

    @Override protected void onBindDialogView(View v) {
        super.onBindDialogView(v);
        bind(v, R.id.media_volume_seekbar, R.id.media_mute_button, AudioManager.STREAM_MUSIC);
        bind(v, R.id.ringer_volume_seekbar, R.id.ringer_mute_button, AudioManager.STREAM_RING);
        bind(v, R.id.notification_volume_seekbar, R.id.notification_mute_button, AudioManager.STREAM_NOTIFICATION);
        bind(v, R.id.alarm_volume_seekbar, R.id.alarm_mute_button, AudioManager.STREAM_ALARM);
    }

    @Override protected void onDialogClosed(boolean positive) {
        super.onDialogClosed(positive);
        handler.removeCallbacks(stopSample);
        stopSample.run();
    }

    private void bind(View root, int seekId, int muteId, final int stream) {
        final Context c = getContext();
        final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        final SeekBar sb = (SeekBar) root.findViewById(seekId);
        final ImageView mute = (ImageView) root.findViewById(muteId);
        final int[] last = {Math.max(1, am.getStreamMaxVolume(stream) / 2)};
        sb.setMax(am.getStreamMaxVolume(stream));
        sb.setProgress(am.getStreamVolume(stream));
        icon(mute, am.getStreamVolume(stream));
        sb.setOnSeekBarChangeListener(new SeekPreference.Seek() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                set(am, stream, p);
                icon(mute, am.getStreamVolume(stream));
            }
            @Override public void onStopTrackingTouch(SeekBar s) { play(stream); }
        });
        mute.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int cur = am.getStreamVolume(stream);
                if (cur > 0) { last[0] = cur; set(am, stream, 0); }
                else { set(am, stream, last[0]); play(stream); }
                int now = am.getStreamVolume(stream);
                sb.setProgress(now);
                icon(mute, now);
            }
        });
    }

    private void set(AudioManager am, int stream, int v) {
        try { am.setStreamVolume(stream, v, 0); }
        catch (SecurityException e) { Toast.makeText(getContext(), "Not allowed right now (Do Not Disturb?)", Toast.LENGTH_SHORT).show(); }
    }

    private static void icon(ImageView iv, int vol) {
        iv.setImageResource(vol == 0 ? android.R.drawable.ic_lock_silent_mode : android.R.drawable.ic_lock_silent_mode_off);
    }

    private void play(int stream) {
        handler.removeCallbacks(stopSample);
        stopSample.run();
        int type = stream == AudioManager.STREAM_RING ? RingtoneManager.TYPE_RINGTONE
                : stream == AudioManager.STREAM_ALARM ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION;
        try {
            Uri u = RingtoneManager.getDefaultUri(type);
            Ringtone r = RingtoneManager.getRingtone(getContext(), u);
            if (r == null) return;
            r.setStreamType(stream);
            r.play();
            sample = r;
            handler.postDelayed(stopSample, 1200);
        } catch (Exception ignored) { }
    }
}
