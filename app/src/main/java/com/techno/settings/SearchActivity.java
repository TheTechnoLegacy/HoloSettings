package com.techno.settings;

import android.app.Activity;
import android.content.Intent;
import android.content.res.XmlResourceParser;
import android.os.Bundle;
import android.preference.PreferenceActivity;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.xmlpull.v1.XmlPullParser;

/**
 * Search as you type. The page list is read from res/xml/headers.xml, so new pages are searchable automatically;
 * ROWS adds the settings inside pages so e.g. "brightness" finds Display.
 */
public class SearchActivity extends Activity {
    private static final String NS = "http://schemas.android.com/apk/res/android";

    /** {setting, page it lives on} */
    private static final String[][] ROWS = {
            {"Wi-Fi networks", "Wi-Fi"}, {"Add network", "Wi-Fi"}, {"Scan for networks", "Wi-Fi"},
            {"Paired devices", "Bluetooth"}, {"Rename phone", "Bluetooth"}, {"Visibility", "Bluetooth"},
            {"Billing cycle", "Data usage"}, {"Mobile data", "Data usage"}, {"Wi-Fi data usage", "Data usage"},
            {"Airplane mode", "More\u2026"}, {"NFC", "More\u2026"}, {"VPN", "More\u2026"}, {"Tethering", "More\u2026"},
            {"Volumes", "Sound"}, {"Phone ringtone", "Sound"}, {"Default notification sound", "Sound"}, {"Touch sounds", "Sound"},
            {"Screen lock sound", "Sound"}, {"Vibrate when ringing", "Sound"}, {"Dial pad touch tones", "Sound"}, {"Music effects", "Sound"},
            {"Brightness", "Display"}, {"Wallpaper", "Display"}, {"Sleep", "Display"}, {"Font size", "Display"},
            {"Auto-rotate screen", "Display"}, {"Daydream", "Display"}, {"Cast screen", "Display"},
            {"Total space", "Storage"}, {"Cached data", "Storage"}, {"Downloads", "Storage"}, {"Pictures, videos", "Storage"},
            {"Battery level", "Battery"}, {"Battery history", "Battery"}, {"Screen time", "Battery"},
            {"Screen lock", "Security"}, {"Encryption", "Security"}, {"Make passwords visible", "Security"},
            {"Device administrators", "Security"}, {"Unknown sources", "Security"}, {"Trusted credentials", "Security"},
            {"Language", "Language & input"}, {"Keyboard", "Language & input"}, {"Spell checker", "Language & input"},
            {"Personal dictionary", "Language & input"}, {"Text-to-speech output", "Language & input"}, {"Pointer speed", "Language & input"},
            {"Use 24-hour format", "Date & time"}, {"Choose date format", "Date & time"}, {"Time zone", "Date & time"},
            {"Automatic date & time", "Date & time"},
            {"Large text", "Accessibility"}, {"Accessibility services", "Accessibility"}, {"Captions", "Accessibility"},
            {"Model number", "About phone"}, {"Android version", "About phone"}, {"Kernel version", "About phone"},
            {"Build number", "About phone"}, {"Baseband version", "About phone"}, {"Legal information", "About phone"},
            {"Larp Android version", "Developer options"}, {"Mock phone model", "Developer options"},
            {"Add Search button", "Developer options"}, {"Turn on Android 4.4's Settings", "Developer options"}, {"Mock manufacturer", "Developer options"},
            {"Mock build number", "Developer options"}, {"Mock kernel version", "Developer options"},
            {"Mock baseband version", "Developer options"}, {"Mock security patch level", "Developer options"},
            {"View crash log", "Developer options"}, {"Reset all mocks", "Developer options"},
    };

    static class Page { String title, category, fragment; final android.os.Bundle args = new android.os.Bundle(); }
    static class Hit { String title, where, page; }

    private final Map<String, Page> pages = new LinkedHashMap<String, Page>();
    private final List<Hit> all = new ArrayList<Hit>();
    private final List<Hit> shown = new ArrayList<Hit>();
    private Adapter adapter;
    private TextView empty;

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        setContentView(R.layout.search);
        setTitle("Search");
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        loadPages();
        for (Page p : pages.values()) {
            Hit h = new Hit();
            h.title = p.title;
            h.where = p.category;
            h.page = p.title;
            all.add(h);
        }
        for (String[] r : ROWS) {
            if (!pages.containsKey(r[1])) continue;
            Hit h = new Hit();
            h.title = r[0];
            h.where = "in " + r[1];
            h.page = r[1];
            all.add(h);
        }
        adapter = new Adapter();
        ListView list = (ListView) findViewById(R.id.results);
        empty = (TextView) findViewById(R.id.empty);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) { open(shown.get(pos)); }
        });
        ((EditText) findViewById(R.id.query)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { filter(s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });
        filter("");
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        if (mi.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(mi);
    }

    private void loadPages() {
        try {
            XmlResourceParser p = getResources().getXml(R.xml.headers);
            String cat = "";
            Page cur = null;
            int ev;
            while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    String n = p.getName();
                    if (n.equals("header")) {
                        String title = p.getAttributeValue(NS, "title");
                        String frag = p.getAttributeValue(NS, "fragment");
                        if (frag == null) { cat = title; cur = null; }
                        else {
                            cur = new Page();
                            cur.title = title; cur.category = cat; cur.fragment = frag;
                            pages.put(title, cur);
                        }
                    } else if (n.equals("extra") && cur != null) {
                        cur.args.putString(p.getAttributeValue(NS, "name"), p.getAttributeValue(NS, "value"));
                    }
                } else if (ev == XmlPullParser.END_TAG && p.getName().equals("header")) {
                    cur = null;
                }
            }
        } catch (Exception ignored) { }
        if (!Larp.kitkat(this)) for (String t : Larp.KITKAT_ONLY_TITLES) pages.remove(t);
    }

    private void filter(String q) {
        shown.clear();
        String[] words = q.toLowerCase(Locale.getDefault()).trim().split("\\s+");
        for (Hit h : all) {
            String hay = (h.title + " " + h.where).toLowerCase(Locale.getDefault());
            boolean ok = true;
            for (String w : words) if (w.length() > 0 && !hay.contains(w)) { ok = false; break; }
            if (ok) shown.add(h);
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Opens the page the same way tapping its header would. */
    private void open(Hit h) {
        Page p = pages.get(h.page);
        if (p == null) return;
        String cls = p.args.getString("class"), act = p.args.getString("act");
        try {
            if (cls != null) {
                startActivity(new Intent(this, Class.forName(cls)));
            } else if (act != null) {
                try { startActivity(new Intent(act)); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            } else {
                Intent i = new Intent(this, SettingsActivity.class);
                i.putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT, p.fragment);
                i.putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS, p.args);
                i.putExtra(PreferenceActivity.EXTRA_NO_HEADERS, true);
                i.putExtra("techno_title", p.title);
                startActivity(i);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Can't open that screen", Toast.LENGTH_SHORT).show();
        }
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(SearchActivity.this).inflate(android.R.layout.simple_list_item_2, parent, false);
            Hit h = shown.get(i);
            ((TextView) v.findViewById(android.R.id.text1)).setText(h.title);
            ((TextView) v.findViewById(android.R.id.text2)).setText(h.where);
            return v;
        }
    }
}
