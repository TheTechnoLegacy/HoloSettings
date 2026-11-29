package com.techno.settings;

import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Drawable;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.preference.PreferenceActivity;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.ListAdapter;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * Main menu. Structure follows AOSP 4.4 Settings.java: title-only headers are categories
 * (TextView with listSeparatorTextViewStyle), Wi-Fi and Bluetooth rows carry an inline Switch,
 * everything else is a normal icon/title/summary row.
 */
public class SettingsActivity extends PreferenceActivity {
    private static final int SEARCH_ID = 9001;
    private List<Header> headers;
    private HeaderAdapter adapter;
    private String accountSig;
    private static final int REQ_ACCOUNTS = 77;

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        String t = getIntent().getStringExtra("techno_title"); // set when opened from Search
        if (t != null) setTitle(t);
    }

    /** "Add Search button" in Developer options puts a search icon in the action bar. */
    @Override public boolean onCreateOptionsMenu(Menu menu) {
        if (Larp.searchEnabled(this)) {
            menu.add(0, SEARCH_ID, 0, "Search").setIcon(android.R.drawable.ic_menu_search)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        }
        return super.onCreateOptionsMenu(menu);
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == SEARCH_ID) { startActivity(new Intent(this, SearchActivity.class)); return true; }
        return super.onOptionsItemSelected(item);
    }

    @Override public void onBuildHeaders(List<Header> target) {
        headers = target;
        loadHeadersFromResource(R.xml.headers, target);
        if (!Larp.kitkat(this)) { // 4.3 list: no Home or Printing
            for (int i = target.size() - 1; i >= 0; i--) {
                long id = target.get(i).id;
                if (id == R.id.home_settings || id == R.id.print_settings) target.remove(i);
            }
        }
        addAccountHeaders(target);
        if (adapter != null) adapter.setAll(target); // rebuilt by invalidateHeaders()
    }

    /** Like AOSP's updateHeaderList: one row per account type that has accounts, under the Accounts category. */
    private void addAccountHeaders(List<Header> target) {
        accountSig = Accts.signature(this);
        int idx = -1;
        for (int i = 0; i < target.size(); i++) if (target.get(i).id == R.id.account_settings) idx = i;
        if (idx < 0) return;
        List<Header> add = new ArrayList<Header>();
        if (!Accts.hasPermission(this)) {
            Header h = new Header();
            h.title = "Show accounts";
            h.summary = "Allow access to list your accounts";
            h.iconRes = R.drawable.ic_settings_security;
            h.fragment = PrefsFragment.class.getName();
            h.fragmentArguments = new Bundle();
            h.fragmentArguments.putBoolean("grant_accounts", true);
            add.add(h);
        } else {
            for (String type : Accts.typesWithAccounts(this)) {
                Header h = new Header();
                h.id = 1000 + add.size();
                h.title = Accts.label(this, type);
                h.fragment = AccountsFragment.class.getName();
                h.fragmentArguments = new Bundle();
                h.fragmentArguments.putString("type", type);
                h.fragmentArguments.putString("icon_type", type);
                add.add(h);
            }
        }
        target.addAll(idx + 1, add);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_ACCOUNTS) invalidateHeaders();
    }

    @Override protected boolean isValidFragment(String name) {
        return PrefsFragment.class.getName().equals(name) || WifiFragment.class.getName().equals(name)
                || WifiAdvancedFragment.class.getName().equals(name)
                || SoundFragment.class.getName().equals(name)
                || StorageFragment.class.getName().equals(name)
                || BatteryFragment.class.getName().equals(name)
                || AboutFragment.class.getName().equals(name)
                || StatusFragment.class.getName().equals(name)
                || DisplayFragment.class.getName().equals(name)
                || LanguageFragment.class.getName().equals(name)
                || BluetoothFragment.class.getName().equals(name)
                || SecurityFragment.class.getName().equals(name)
                || DateTimeFragment.class.getName().equals(name)
                || AccessibilityFragment.class.getName().equals(name)
                || DeveloperFragment.class.getName().equals(name)
                || AccountsFragment.class.getName().equals(name)
                || AccountSyncFragment.class.getName().equals(name);
    }

    @Override public void setListAdapter(ListAdapter a) {
        if (a == null) { super.setListAdapter(null); return; }
        if (a instanceof HeaderAdapter) { // already ours (ListActivity re-sets the adapter)
            adapter = (HeaderAdapter) a;
            super.setListAdapter(a);
            return;
        }
        if (headers == null || headers.isEmpty()) {
            // After a rotation, theme change or process restart PreferenceActivity restores the headers from its saved
            // state and never calls onBuildHeaders(), so take them from the stock adapter it hands us. Without this
            // the stock adapter stayed in use and the categories were drawn as plain headers again.
            List<Header> restored = new ArrayList<Header>();
            for (int i = 0; i < a.getCount(); i++) {
                Object o = a.getItem(i);
                if (o instanceof Header) restored.add((Header) o);
            }
            if (restored.isEmpty()) { super.setListAdapter(a); return; }
            headers = restored;
        }
        adapter = new HeaderAdapter(this, new ArrayList<Header>(headers));
        super.setListAdapter(adapter);
    }

    @Override protected void onResume() {
        super.onResume();
        if (adapter != null) adapter.resume();
        invalidateOptionsMenu();
        PowerWidget.updateAll(this); // e.g. brightness permission granted
        if (!Accts.signature(this).equals(accountSig)) invalidateHeaders(); // account added/removed or permission granted
    }

    @Override protected void onPause() {
        super.onPause();
        if (adapter != null) adapter.pause();
    }

    /** Headers whose <extra name="act"> is set launch that system screen instead of opening a page. */
    @Override public void onHeaderClick(Header header, int position) {
        Bundle a = header.fragmentArguments;
        if (a != null && a.getBoolean("grant_accounts")) {
            requestPermissions(new String[]{Accts.PERM}, REQ_ACCOUNTS);
            return;
        }
        String cls = a == null ? null : a.getString("class");
        if (cls != null) {
            try { startActivity(new Intent(this, Class.forName(cls))); } catch (Exception e) { Toast.makeText(this, "Can't open that screen", Toast.LENGTH_SHORT).show(); }
            return;
        }
        String act = a == null ? null : a.getString("act");
        if (act != null) {
            try { startActivity(new Intent(act)); }
            catch (Exception e) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
                catch (Exception e2) { Toast.makeText(this, "Can't open that screen", Toast.LENGTH_SHORT).show(); }
            }
            return;
        }
        super.onHeaderClick(header, position);
    }

    private static class HeaderAdapter extends ArrayAdapter<Header> {
        static final int HEADER_TYPE_CATEGORY = 0;
        static final int HEADER_TYPE_NORMAL = 1;
        static final int HEADER_TYPE_SWITCH = 2;
        private static final int HEADER_TYPE_COUNT = HEADER_TYPE_SWITCH + 1;

        private static class HeaderViewHolder {
            ImageView icon;
            TextView title;
            TextView summary;
            Switch switch_;
        }

        private final LayoutInflater mInflater;
        private final WifiManager mWifi;
        private final BluetoothAdapter mBt;
        private boolean mResumed;

        private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { notifyDataSetChanged(); }
        };

        static int getHeaderType(Header header) {
            if (header.fragment == null && header.intent == null) {
                return HEADER_TYPE_CATEGORY;
            } else if (header.id == R.id.wifi_settings || header.id == R.id.bluetooth_settings) {
                return HEADER_TYPE_SWITCH;
            } else {
                return HEADER_TYPE_NORMAL;
            }
        }

        HeaderAdapter(Context context, List<Header> objects) {
            super(context, 0, objects);
            mInflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
            mWifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            mBt = BluetoothAdapter.getDefaultAdapter();
        }

        @Override public int getItemViewType(int position) { return getHeaderType(getItem(position)); }
        @Override public boolean areAllItemsEnabled() { return false; } // because of categories
        @Override public boolean isEnabled(int position) { return getItemViewType(position) != HEADER_TYPE_CATEGORY; }
        @Override public int getViewTypeCount() { return HEADER_TYPE_COUNT; }
        @Override public boolean hasStableIds() { return true; }

        /** In the 4.3 look, icons that changed in 4.4 use their "_43" version (e.g. the location crosshair). */
        private int menuIcon(int res) {
            if (res == 0 || Larp.kitkat(getContext())) return res;
            try {
                String name = getContext().getResources().getResourceEntryName(res);
                int alt = getContext().getResources().getIdentifier(name + "_43", "drawable", getContext().getPackageName());
                return alt != 0 ? alt : res;
            } catch (Exception e) { return res; }
        }

        void setAll(List<Header> l) {
            setNotifyOnChange(false);
            clear();
            addAll(l);
            notifyDataSetChanged();
            setNotifyOnChange(true);
        }

        void resume() {
            if (mResumed) return;
            mResumed = true;
            IntentFilter f = new IntentFilter();
            f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            getContext().registerReceiver(mReceiver, f);
            notifyDataSetChanged();
        }

        void pause() {
            if (!mResumed) return;
            mResumed = false;
            try { getContext().unregisterReceiver(mReceiver); } catch (Exception ignored) { }
        }

        private boolean wifiOn() {
            int s = mWifi.getWifiState();
            return s == WifiManager.WIFI_STATE_ENABLED || s == WifiManager.WIFI_STATE_ENABLING;
        }

        private boolean btOn() {
            try {
                int s = mBt.getState();
                return s == BluetoothAdapter.STATE_ON || s == BluetoothAdapter.STATE_TURNING_ON;
            } catch (SecurityException e) { return false; }
        }

        private void bindSwitch(Header header, Switch sw) {
            sw.setOnCheckedChangeListener(null);
            final boolean wifi = header.id == R.id.wifi_settings;
            if (!wifi && mBt == null) { sw.setChecked(false); sw.setEnabled(false); return; }
            sw.setEnabled(true);
            sw.setChecked(wifi ? wifiOn() : btOn());
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                    boolean ok = false;
                    try {
                        if (wifi) ok = mWifi.setWifiEnabled(on);
                        else ok = on ? mBt.enable() : mBt.disable();
                    } catch (Exception ignored) { }
                    if (!ok) {
                        Toast.makeText(getContext(), "Android blocked this change", Toast.LENGTH_SHORT).show();
                        notifyDataSetChanged();
                    }
                }
            });
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            HeaderViewHolder holder;
            Header header = getItem(position);
            int headerType = getHeaderType(header);
            View view = null;

            if (convertView == null) {
                holder = new HeaderViewHolder();
                switch (headerType) {
                    case HEADER_TYPE_CATEGORY:
                        view = new TextView(getContext(), null, android.R.attr.listSeparatorTextViewStyle);
                        holder.title = (TextView) view;
                        break;
                    case HEADER_TYPE_SWITCH:
                        view = mInflater.inflate(R.layout.row_header_switch, parent, false);
                        holder.icon = (ImageView) view.findViewById(R.id.icon);
                        holder.title = (TextView) view.findViewById(android.R.id.title);
                        holder.summary = (TextView) view.findViewById(android.R.id.summary);
                        holder.switch_ = (Switch) view.findViewById(R.id.switchWidget);
                        break;
                    case HEADER_TYPE_NORMAL:
                        view = mInflater.inflate(R.layout.row_header, parent, false);
                        holder.icon = (ImageView) view.findViewById(R.id.icon);
                        holder.title = (TextView) view.findViewById(android.R.id.title);
                        holder.summary = (TextView) view.findViewById(android.R.id.summary);
                        break;
                }
                view.setTag(holder);
            } else {
                view = convertView;
                holder = (HeaderViewHolder) view.getTag();
            }

            // All view fields must be updated every time, because the view may be recycled
            switch (headerType) {
                case HEADER_TYPE_CATEGORY:
                    holder.title.setText(header.getTitle(getContext().getResources()));
                    break;
                case HEADER_TYPE_SWITCH:
                    bindSwitch(header, holder.switch_);
                    updateCommonHeaderView(header, holder);
                    break;
                case HEADER_TYPE_NORMAL:
                    updateCommonHeaderView(header, holder);
                    break;
            }
            return view;
        }

        private void updateCommonHeaderView(Header header, HeaderViewHolder holder) {
            Bundle args = header.fragmentArguments;
            String iconType = args == null ? null : args.getString("icon_type"); // account types use the authenticator's icon
            Drawable d = iconType == null ? null : Accts.icon(getContext(), iconType);
            if (d != null) holder.icon.setImageDrawable(d); else holder.icon.setImageResource(menuIcon(header.iconRes));
            holder.title.setText(header.getTitle(getContext().getResources()));
            CharSequence summary = header.getSummary(getContext().getResources());
            if (!TextUtils.isEmpty(summary)) {
                holder.summary.setVisibility(View.VISIBLE);
                holder.summary.setText(summary);
            } else {
                holder.summary.setVisibility(View.GONE);
            }
        }
    }
}
