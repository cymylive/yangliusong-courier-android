package com.yangliusong.courier;

import android.content.Context;
import android.content.SharedPreferences;

/** 本地配置与登录态存储（私有 SharedPreferences，不开启系统备份）。 */
final class AppConfig {
    static final String DEFAULT_BASE_URL = "http://132.232.154.44";
    private static final String PREFS = "yls_courier";

    private AppConfig() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String baseUrl(Context c) {
        String u = prefs(c).getString("base_url", DEFAULT_BASE_URL);
        if (u == null || u.trim().isEmpty()) u = DEFAULT_BASE_URL;
        u = u.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    static String token(Context c) {
        String t = prefs(c).getString("token", "");
        return t == null ? "" : t;
    }

    static boolean hasToken(Context c) {
        return !token(c).isEmpty();
    }

    static void saveSession(Context c, String token, String name, String phone) {
        prefs(c).edit()
                .putString("token", token)
                .putString("courier_name", name == null ? "" : name)
                .putString("courier_phone", phone == null ? "" : phone)
                .remove("known_ids")
                .remove("last_refresh")
                .apply();
    }

    static void clearSession(Context c) {
        prefs(c).edit().remove("token").remove("known_ids").remove("last_refresh").apply();
    }
}
