package com.techno.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.provider.Settings;
import android.text.format.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Date &amp; time after AOSP 4.4 DateTimeSettings. The 24-hour format and date format are real settings. Setting the
 * date, time, time zone and the automatic switches is system-only, so those rows show the current value and open the system screen.
 */
public class DateTimeFragment extends PreferenceFragment implements Preference.OnPreferenceChangeListener {
    private static final String[] FORMAT_VALUES = {"", "MM-dd-yyyy", "dd-MM-yyyy", "yyyy-MM-dd"};
    private Preference autoTime, autoZone, date, time, zone;
    private CheckBoxPreference h24;
    private ListPreference dateFormat;

    private Preference row(String key, String title) {
        Preference p = new Preference(getActivity());
        p.setKey(key);
        p.setTitle(title);
        getPreferenceScreen().addPreference(p);
        return p;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Context c = getActivity();
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(c));
        autoTime = row("auto_time", "Automatic date & time");
        autoZone = row("auto_zone", "Automatic time zone");
        date = row("date", "Set date");
        time = row("time", "Set time");
        zone = row("timezone", "Select time zone");
        h24 = new CheckBoxPreference(c);
        h24.setKey("24 hour");
        h24.setTitle("Use 24-hour format");
        h24.setSummaryOn("13:00");
        h24.setSummaryOff("1:00 PM");
        h24.setPersistent(false);
        h24.setOnPreferenceChangeListener(this);
        getPreferenceScreen().addPreference(h24);

        dateFormat = new ListPreference(c);
        dateFormat.setKey("date_format");
        dateFormat.setTitle("Choose date format");
        dateFormat.setDialogTitle("Choose date format");
        dateFormat.setPersistent(false);
        Calendar sample = Calendar.getInstance();
        sample.set(sample.get(Calendar.YEAR), Calendar.DECEMBER, 31, 13, 0, 0);
        Date d = sample.getTime();
        CharSequence[] names = new CharSequence[FORMAT_VALUES.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = i == 0 ? "Regional (" + DateFormat.getDateFormat(c).format(d) + ")"
                    : new SimpleDateFormat(FORMAT_VALUES[i], Locale.getDefault()).format(d);
        }
        dateFormat.setEntries(names);
        dateFormat.setEntryValues(FORMAT_VALUES);
        dateFormat.setOnPreferenceChangeListener(this);
        getPreferenceScreen().addPreference(dateFormat);
    }

    @Override public void onResume() {
        super.onResume();
        Context c = getActivity();
        ContentResolver cr = c.getContentResolver();
        Date now = new Date();
        autoTime.setSummary(Settings.Global.getInt(cr, Settings.Global.AUTO_TIME, 0) != 0 ? "On. Use network-provided time" : "Off");
        autoZone.setSummary(Settings.Global.getInt(cr, Settings.Global.AUTO_TIME_ZONE, 0) != 0 ? "On. Use network-provided time zone" : "Off");
        date.setSummary(DateFormat.getLongDateFormat(c).format(now));
        time.setSummary(DateFormat.getTimeFormat(c).format(now));
        zone.setSummary(zoneText());
        h24.setChecked(DateFormat.is24HourFormat(c));
        String cur = Settings.System.getString(cr, Settings.System.DATE_FORMAT);
        dateFormat.setValue(cur == null ? "" : cur);
        dateFormat.setSummary(dateFormat.getEntry());
    }

    private static String zoneText() {
        TimeZone tz = TimeZone.getDefault();
        long now = System.currentTimeMillis();
        int mins = tz.getOffset(now) / 60000;
        String sign = mins < 0 ? "-" : "+";
        mins = Math.abs(mins);
        return String.format(Locale.US, "GMT%s%02d:%02d, ", sign, mins / 60, mins % 60) + tz.getDisplayName(tz.inDaylightTime(new Date(now)), TimeZone.LONG);
    }

    @Override public boolean onPreferenceChange(Preference p, Object v) {
        if (!Perm.ensureWrite(getActivity())) return false;
        ContentResolver cr = getActivity().getContentResolver();
        if (p == h24) {
            Settings.System.putString(cr, Settings.System.TIME_12_24, ((Boolean) v) ? "24" : "12");
            return true;
        }
        if (p == dateFormat) {
            String s = (String) v;
            Settings.System.putString(cr, Settings.System.DATE_FORMAT, s);
            dateFormat.setValue(s);
            dateFormat.setSummary(dateFormat.getEntry());
            return true;
        }
        return false;
    }

    @Override public boolean onPreferenceTreeClick(PreferenceScreen ps, Preference p) {
        if (p == autoTime || p == autoZone || p == date || p == time || p == zone) {
            try { startActivity(new Intent(Settings.ACTION_DATE_SETTINGS)); }
            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { } }
            return true;
        }
        return super.onPreferenceTreeClick(ps, p);
    }
}
