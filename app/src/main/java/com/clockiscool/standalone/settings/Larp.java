package com.clockiscool.standalone.settings;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * Fake values shown in this app only: the larped Android version and the mocked About phone rows
 * (model, manufacturer, build number, kernel, baseband, security patch). Other apps and the system never see them.
 */
final class Larp {
    private Larp() { }

    static final String[] VERSIONS = {"4.0", "4.1", "4.2", "4.3", "4.4"};
    private static final String PREFS = "larp", KEY_ON = "enabled", KEY_VERSION = "version", KEY_SEARCH = "search_button";

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    // ---------- Android version ----------
    static boolean enabled(Context c) { return sp(c).getBoolean(KEY_ON, false); }

    /** The saved version, or 4.4 if none was chosen yet. */
    static String version(Context c) { return sp(c).getString(KEY_VERSION, VERSIONS[VERSIONS.length - 1]); }

    static void set(Context c, boolean on, String version) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean(KEY_ON, on);
        if (version != null) e.putString(KEY_VERSION, version);
        e.apply();
    }

    /** What to show as the Android version. */
    static String androidVersion(Context c) { return enabled(c) ? version(c) : Build.VERSION.RELEASE; }

    // ---------- "You are now a developer" (7 taps on Build number) ----------
    static boolean devUnlocked(Context c) { return sp(c).getBoolean("dev_unlocked", false); }

    static void setDevUnlocked(Context c, boolean on) { sp(c).edit().putBoolean("dev_unlocked", on).apply(); }

    // ---------- search button ----------
    static boolean searchEnabled(Context c) { return sp(c).getBoolean(KEY_SEARCH, false); }

    static void setSearch(Context c, boolean on) { sp(c).edit().putBoolean(KEY_SEARCH, on).apply(); }

    // ---------- Settings UI style (4.3 / 4.4 / 5.0 Experimental) ----------
    static final String STYLE_43 = "4.3";
    static final String STYLE_44 = "4.4";
    static final String STYLE_50 = "5.0";
    private static final String KEY_KITKAT = "kitkat_theme";
    private static final String KEY_STYLE = "settings_style";

    static String style(Context c) {
        String s = sp(c).getString(KEY_STYLE, null);
        if (STYLE_43.equals(s) || STYLE_44.equals(s) || STYLE_50.equals(s)) return s;
        return sp(c).getBoolean(KEY_KITKAT, false) ? STYLE_44 : STYLE_43;
    }

    static void setStyle(Context c, String s) {
        if (!STYLE_43.equals(s) && !STYLE_44.equals(s) && !STYLE_50.equals(s)) s = STYLE_43;
        sp(c).edit()
                .putString(KEY_STYLE, s)
                .putBoolean(KEY_KITKAT, !STYLE_43.equals(s))
                .apply();
        applyLauncherIcon(c, s);
    }

    static boolean kitkat(Context c) { return !STYLE_43.equals(style(c)); }

    static boolean lollipop(Context c) { return STYLE_50.equals(style(c)); }

    static void setKitkat(Context c, boolean on) {
        setStyle(c, on ? STYLE_44 : STYLE_43);
    }

    /** The launcher icon is switched by enabling one of three activity-aliases (Launcher43 / Launcher44 / Launcher50). */
    static void applyLauncherIcon(Context c, String style) {
        PackageManager pm = c.getPackageManager();
        ComponentName a43 = new ComponentName(c, "com.clockiscool.standalone.settings.Launcher43");
        ComponentName a44 = new ComponentName(c, "com.clockiscool.standalone.settings.Launcher44");
        ComponentName a50 = new ComponentName(c, "com.clockiscool.standalone.settings.Launcher50");
        ComponentName target = STYLE_50.equals(style) ? a50 : (STYLE_44.equals(style) ? a44 : a43);
        // Enable the new one first so there is always a launcher entry
        pm.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        if (target != a43) pm.setComponentEnabledSetting(a43, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        if (target != a44) pm.setComponentEnabledSetting(a44, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        if (target != a50) pm.setComponentEnabledSetting(a50, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    /** Call before super.onCreate() in every activity: 4.3 = translucent Holo, 4.4 = solid Holo, 5.0 = Material. */
    static void applyTheme(Activity a) {
        String s = style(a);
        if (STYLE_50.equals(s)) {
            a.setTheme(R.style.Theme_Settings50);
        } else if (STYLE_44.equals(s)) {
            a.setTheme(R.style.Theme_Settings44);
        } else {
            a.setTheme(R.style.Theme_Settings43);
        }
    }

    /** The action bar shows the launcher icon: 4.3 sliders, 4.4 gear, or 5.0 Material gear. */
    static int actionBarIcon(Context c) {
        String s = style(c);
        if (STYLE_50.equals(s)) return R.mipmap.ic_launcher_50;
        if (STYLE_44.equals(s)) return R.mipmap.ic_launcher_44;
        return R.mipmap.ic_launcher;
    }

    /** Header titles that only exist in the Android 4.4 list. */
    static final String[] KITKAT_ONLY_TITLES = {"Home", "Printing"};

    // ---------- mocked text values ----------
    // The "model" keys keep the names used by the first version so an already saved model still works.
    private static String onKey(String k) { return k.equals("model") ? "mock_enabled" : "mock_" + k + "_on"; }
    private static String textKey(String k) { return k.equals("model") ? "mock_model" : "mock_" + k + "_text"; }

    static boolean mockOn(Context c, String key) { return sp(c).getBoolean(onKey(key), false); }

    /** The text the user typed, or "" if none yet. */
    static String mockText(Context c, String key) { return sp(c).getString(textKey(key), ""); }

    static void setMock(Context c, String key, boolean on, String text) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean(onKey(key), on);
        if (text != null) e.putString(textKey(key), text);
        e.apply();
    }

    /** The mocked text if that mock is on and has text, otherwise the real value. */
    static String mocked(Context c, String key, String real) {
        String m = mockText(c, key).trim();
        return mockOn(c, key) && m.length() > 0 ? m : real;
    }

    static String phoneModel(Context c) { return mocked(c, "model", Build.MODEL); }

    /** Turns off every larp and mock and forgets the typed values. The Search button and Settings UI style are kept. */
    static void resetAll(Context c) {
        boolean search = searchEnabled(c), dev = devUnlocked(c);
        String st = style(c);
        sp(c).edit().clear()
                .putBoolean(KEY_SEARCH, search)
                .putString(KEY_STYLE, st)
                .putBoolean(KEY_KITKAT, !STYLE_43.equals(st))
                .putBoolean("dev_unlocked", dev)
                .apply();
    }
}
