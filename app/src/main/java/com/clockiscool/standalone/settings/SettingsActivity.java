package com.clockiscool.standalone.settings;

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
    private String appliedStyle;
    private View lollipopDashboard;
    private static final int REQ_ACCOUNTS = 77;

    @Override protected void onRestoreInstanceState(Bundle state) {
        try {
            super.onRestoreInstanceState(state);
        } catch (ClassCastException ignored) {
            // Theme switched between Holo (ActionBarView) and Material (Toolbar)
        }
    }

    @Override protected void onCreate(Bundle b) {
        appliedStyle = Larp.style(this);
        Larp.applyTheme(this);
        super.onCreate(b);
        String t = getIntent().getStringExtra("techno_title"); // set when opened from Search or header panel
        if (t != null) setTitle(t);
        android.app.ActionBar ab = getActionBar();
        if (ab != null) {
            if (onIsHidingHeaders()) {
                ab.setDisplayHomeAsUpEnabled(true);
                if (Larp.lollipop(this)) {
                    ab.setDisplayShowHomeEnabled(false);
                }
            } else if (Larp.lollipop(this)) {
                ab.setDisplayShowHomeEnabled(false);
            }
        }
        getFragmentManager().addOnBackStackChangedListener(new android.app.FragmentManager.OnBackStackChangedListener() {
            @Override public void onBackStackChanged() {
                if (getFragmentManager().getBackStackEntryCount() == 0 && !onIsHidingHeaders()) {
                    clearActionBarCustomView();
                }
                invalidateOptionsMenu();
            }
        });
        if (Larp.lollipop(this) && !onIsHidingHeaders() && !onIsMultiPane()) {
            attachLollipopDashboard();
        }
    }

    private void clearActionBarCustomView() {
        android.app.ActionBar ab = getActionBar();
        if (ab != null) {
            ab.setDisplayOptions(0, android.app.ActionBar.DISPLAY_SHOW_CUSTOM);
            ab.setCustomView(null);
        }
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
        if (item.getItemId() == android.R.id.home) {
            if (onIsHidingHeaders()) {
                finish();
                return true;
            }
            boolean handled = super.onOptionsItemSelected(item);
            detachPrefsFragmentIfHeadersVisible();
            return handled;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override public void startPreferencePanel(String fragmentClass, Bundle args, int titleRes,
            CharSequence titleText, android.app.Fragment resultTo, int resultRequestCode) {
        if (!onIsMultiPane()) {
            Intent i = onBuildStartFragmentIntent(fragmentClass, args, titleRes, 0);
            i.putExtra(EXTRA_NO_HEADERS, true);
            if (titleText != null && titleText.length() > 0) {
                i.putExtra("techno_title", titleText.toString());
            } else if (titleRes != 0) {
                i.putExtra("techno_title", getString(titleRes));
            }
            if (resultTo != null) {
                resultTo.startActivityForResult(i, resultRequestCode);
            } else {
                startActivity(i);
            }
            return;
        }
        super.startPreferencePanel(fragmentClass, args, titleRes, titleText, resultTo, resultRequestCode);
    }

    @Override public void onBackPressed() {
        super.onBackPressed();
        if (!isFinishing() && getFragmentManager().getBackStackEntryCount() == 0) {
            detachPrefsFragmentIfHeadersVisible();
        }
    }

    /**
     * PreferenceActivity on modern Android hides prefs_frame on Back without removing the fragment
     * from FragmentManager, leaving its ActionBar switch and options menu stuck on the headers screen.
     */
    private void detachPrefsFragmentIfHeadersVisible() {
        if (onIsMultiPane() || onIsHidingHeaders()) return;
        int prefsFrameId = getResources().getIdentifier("prefs_frame", "id", "android");
        View prefsFrame = prefsFrameId != 0 ? findViewById(prefsFrameId) : null;
        if (prefsFrame != null && prefsFrame.getVisibility() == View.VISIBLE) return;
        int prefsId = getResources().getIdentifier("prefs", "id", "android");
        if (prefsId != 0) {
            android.app.Fragment f = getFragmentManager().findFragmentById(prefsId);
            if (f != null) {
                getFragmentManager().beginTransaction().remove(f).commitAllowingStateLoss();
            }
        }
        clearActionBarCustomView();
        invalidateOptionsMenu();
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

    // ---------- Android 5.0 Lollipop Material Dashboard (Experimental) ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void attachLollipopDashboard() {
        List<Header> list = headers;
        if (list == null || list.isEmpty()) {
            list = new ArrayList<Header>();
            onBuildHeaders(list);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setBackgroundColor(0xFFE1E1E0);
        scroll.setFillViewport(true);

        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(0, dp(8), 0, dp(8));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean twoCols = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                || getResources().getConfiguration().smallestScreenWidthDp >= 600;

        // Group headers by category
        String curCat = "Settings";
        List<Header> curItems = new ArrayList<Header>();
        for (Header h : list) {
            boolean isCat = (h.fragment == null && h.intent == null);
            if (isCat) {
                if (!curItems.isEmpty()) {
                    root.addView(buildLollipopCategoryCard(curCat, curItems, twoCols));
                    curItems = new ArrayList<Header>();
                }
                CharSequence t = h.getTitle(getResources());
                curCat = formatLollipopCategoryTitle(t != null ? t.toString() : "");
            } else {
                curItems.add(h);
            }
        }
        if (!curItems.isEmpty()) {
            root.addView(buildLollipopCategoryCard(curCat, curItems, twoCols));
        }

        android.widget.FrameLayout wrapper = new android.widget.FrameLayout(this);
        android.widget.ListView hiddenList = new android.widget.ListView(this);
        hiddenList.setId(android.R.id.list);
        hiddenList.setVisibility(View.GONE);
        wrapper.addView(hiddenList, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrapper.addView(scroll, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        lollipopDashboard = wrapper;
        setContentView(wrapper);
    }

    private static String formatLollipopCategoryTitle(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String lower = raw.toLowerCase(java.util.Locale.US);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private View buildLollipopCategoryCard(String title, List<Header> items, boolean twoCols) {
        android.widget.LinearLayout card = new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setBackgroundColor(0xFFFFFFFF);
        card.setElevation(dp(4));
        android.widget.LinearLayout.LayoutParams cardLp = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, 0, 0, dp(8));
        card.setLayoutParams(cardLp);

        TextView catTv = new TextView(this);
        catTv.setText(title);
        catTv.setTextColor(0xFF009688);
        catTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        catTv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        catTv.setGravity(android.view.Gravity.CENTER_VERTICAL);
        catTv.setPadding(dp(16), 0, dp(16), 0);
        card.addView(catTv, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        if (!twoCols) {
            for (int i = 0; i < items.size(); i++) {
                card.addView(buildLollipopTile(items.get(i), i < items.size() - 1));
            }
        } else {
            for (int i = 0; i < items.size(); i += 2) {
                android.widget.LinearLayout row = new android.widget.LinearLayout(this);
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                View left = buildLollipopTile(items.get(i), false);
                row.addView(left, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (i + 1 < items.size()) {
                    View right = buildLollipopTile(items.get(i + 1), false);
                    row.addView(right, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                } else {
                    View spacer = new View(this);
                    row.addView(spacer, new android.widget.LinearLayout.LayoutParams(0, 0, 1f));
                }
                card.addView(row, new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        return card;
    }

    private View buildLollipopTile(final Header h, boolean showDivider) {
        android.widget.LinearLayout outer = new android.widget.LinearLayout(this);
        outer.setOrientation(android.widget.LinearLayout.VERTICAL);

        android.widget.LinearLayout tile = new android.widget.LinearLayout(this);
        tile.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        tile.setGravity(android.view.Gravity.CENTER_VERTICAL);
        tile.setMinimumHeight(dp(72));
        tile.setClickable(true);

        android.util.TypedValue out = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true);
        tile.setBackgroundResource(out.resourceId);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int iconRes = lollipopIconRes(h);
        if (iconRes != 0) {
            icon.setImageResource(iconRes);
        } else if (h.fragmentArguments != null && h.fragmentArguments.containsKey("icon_type")) {
            Drawable d = Accts.icon(this, h.fragmentArguments.getString("icon_type"));
            if (d != null) icon.setImageDrawable(d);
            else icon.setImageResource(R.drawable.ic_settings_accounts_50);
        } else {
            icon.setImageResource(R.drawable.ic_settings_more_50);
        }
        android.widget.LinearLayout.LayoutParams iconLp = new android.widget.LinearLayout.LayoutParams(dp(24), dp(24));
        iconLp.setMarginStart(dp(16));
        iconLp.setMarginEnd(dp(32));
        tile.addView(icon, iconLp);

        android.widget.LinearLayout textCol = new android.widget.LinearLayout(this);
        textCol.setOrientation(android.widget.LinearLayout.VERTICAL);
        textCol.setPadding(0, dp(12), dp(16), dp(12));

        TextView titleTv = new TextView(this);
        titleTv.setText(h.getTitle(getResources()));
        titleTv.setTextColor(0xDE000000);
        titleTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleTv);

        CharSequence sum = h.getSummary(getResources());
        if (!TextUtils.isEmpty(sum)) {
            TextView sumTv = new TextView(this);
            sumTv.setText(sum);
            sumTv.setTextColor(0x8A000000);
            sumTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            sumTv.setSingleLine(true);
            sumTv.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(sumTv);
        }

        tile.addView(textCol, new android.widget.LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onHeaderClick(h, 0);
            }
        });
        outer.addView(tile, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (showDivider) {
            View div = new View(this);
            div.setBackgroundColor(0x1F000000);
            android.widget.LinearLayout.LayoutParams divLp = new android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
            divLp.setMarginStart(dp(72));
            outer.addView(div, divLp);
        }
        return outer;
    }

    private int lollipopIconRes(Header h) {
        long id = h.id;
        if (id == R.id.wifi_settings) return R.drawable.ic_settings_wireless_50;
        if (id == R.id.bluetooth_settings) return R.drawable.ic_settings_bluetooth2_50;
        if (id == R.id.data_usage_settings) return R.drawable.ic_settings_data_usage_50;
        if (id == R.id.wireless_settings) return R.drawable.ic_settings_more_50;
        if (id == R.id.home_settings) return R.drawable.ic_settings_home_50;
        if (id == R.id.sound_settings) return R.drawable.ic_settings_sound_50;
        if (id == R.id.display_settings) return R.drawable.ic_settings_display_am_50;
        if (id == R.id.storage_settings) return R.drawable.ic_settings_storage_50;
        if (id == R.id.battery_settings) return R.drawable.ic_settings_battery_50;
        if (id == R.id.application_settings) return R.drawable.ic_settings_applications_50;
        if (id == R.id.location_settings) return R.drawable.ic_settings_location_50;
        if (id == R.id.security_settings) return R.drawable.ic_settings_security_50;
        if (id == R.id.language_settings) return R.drawable.ic_settings_language_50;
        if (id == R.id.privacy_settings) return R.drawable.ic_settings_backup_50;
        if (id == R.id.account_add) return R.drawable.ic_settings_accounts_50;
        if (id == R.id.date_time_settings) return R.drawable.ic_settings_date_time_50;
        if (id == R.id.accessibility_settings) return R.drawable.ic_settings_accessibility_50;
        if (id == R.id.print_settings) return R.drawable.ic_settings_print_50;
        if (id == R.id.development_settings) return R.drawable.ic_settings_development_50;
        if (id == R.id.about_settings) return R.drawable.ic_settings_about_50;
        return 0;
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
        if (appliedStyle != null && !appliedStyle.equals(Larp.style(this))) {
            recreate();
            return;
        }
        if (adapter != null) adapter.resume();
        if (!onIsHidingHeaders() && getFragmentManager().getBackStackEntryCount() == 0) {
            clearActionBarCustomView();
        }
        invalidateOptionsMenu();
        PowerWidget.updateAll(this); // e.g. brightness permission granted
        if (!Accts.signature(this).equals(accountSig)) {
            invalidateHeaders(); // account added/removed or permission granted
            if (Larp.lollipop(this) && !onIsHidingHeaders() && !onIsMultiPane()) {
                attachLollipopDashboard();
            }
        }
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
        if (!onIsMultiPane() && header.fragment != null) {
            Intent i = onBuildStartFragmentIntent(header.fragment, header.fragmentArguments,
                    header.titleRes, 0);
            i.putExtra(EXTRA_NO_HEADERS, true);
            CharSequence title = header.getTitle(getResources());
            if (title != null && title.length() > 0) {
                i.putExtra("techno_title", title.toString());
            }
            startActivity(i);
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
            Perm.register(getContext(), mReceiver, f);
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
