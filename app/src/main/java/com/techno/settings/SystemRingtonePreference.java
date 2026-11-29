package com.techno.settings;

import android.content.Context;
import android.media.RingtoneManager;
import android.net.Uri;
import android.preference.RingtonePreference;
import android.util.AttributeSet;
import android.widget.Toast;

/** Like AOSP DefaultRingtonePreference: reads and writes the system default ringtone/notification sound. */
public class SystemRingtonePreference extends RingtonePreference {
    public SystemRingtonePreference(Context c, AttributeSet a) { super(c, a); }

    @Override protected void onSaveRingtone(Uri uri) {
        Context c = getContext();
        if (!Perm.ensureWrite(c)) return;
        try { RingtoneManager.setActualDefaultRingtoneUri(c, getRingtoneType(), uri); }
        catch (Exception e) { Toast.makeText(c, "Couldn't change the sound", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected Uri onRestoreRingtone() {
        return RingtoneManager.getActualDefaultRingtoneUri(getContext(), getRingtoneType());
    }
}
