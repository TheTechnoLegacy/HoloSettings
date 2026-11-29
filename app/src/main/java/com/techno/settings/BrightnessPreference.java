package com.techno.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.preference.DialogPreference;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.SeekBar;

/** Brightness dialog like AOSP BrightnessPreference: a slider plus "Automatic brightness". Needs "Modify system settings". */
public class BrightnessPreference extends DialogPreference {
    private static final int MIN = 10;

    public BrightnessPreference(Context c, AttributeSet a) {
        super(c, a);
        setDialogLayoutResource(R.layout.dialog_brightness);
        setPositiveButtonText(android.R.string.ok);
        setNegativeButtonText(null);
    }

    @Override protected void onClick() {
        if (!Perm.ensureWrite(getContext())) return;
        super.onClick();
    }

    @Override protected void onBindDialogView(View v) {
        super.onBindDialogView(v);
        final ContentResolver cr = getContext().getContentResolver();
        final SeekBar sb = (SeekBar) v.findViewById(R.id.brightness_seek);
        final CheckBox auto = (CheckBox) v.findViewById(R.id.brightness_auto);
        sb.setMax(255 - MIN);
        sb.setProgress(Math.max(0, Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) - MIN));
        boolean on = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
        auto.setChecked(on);
        sb.setEnabled(!on);
        sb.setOnSeekBarChangeListener(new SeekPreference.Seek() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, p + MIN);
            }
        });
        auto.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, checked
                        ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                sb.setEnabled(!checked);
            }
        });
    }
}
