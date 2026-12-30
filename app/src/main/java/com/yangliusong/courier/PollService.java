package com.yangliusong.courier;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * 前台盯单服务：每 20 秒请求 /api/deliveries。
 * 首次运行只记录当前待处理订单（避免登录就狂响），之后出现的新订单 ID 立即发出响铃/震动通知。
 * 同时每 12 小时调用 /api/courier/refresh 自动续期登录令牌（约 30 天有效期）。
 */
public class PollService extends Service {
    private static final String TAG = "YlsPoll";
    static final long POLL_MS = 20000L;
    static final long REFRESH_MS = 12L * 3600L * 1000L;

    private HandlerThread thread;
    private Handler handler;
    private volatile boolean running = false;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            try {
                pollOnce();
            } catch (Exception e) {
                Log.w(TAG, "poll error", e);
            }
            if (running && handler != null) handler.postDelayed(this, POLL_MS);
        }
    };

    public static void start(Context c) {
        if (!AppConfig.hasToken(c)) return;
        try {
            Intent i = new Intent(c, PollService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception e) {
            Log.w(TAG, "start failed", e);
        }
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, PollService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Notifier.ensureChannels(this);
        try {
            startForeground(Notifier.SERVICE_NOTIFICATION_ID, Notifier.ongoing(this, "有新订单会立即提醒您"));
        } catch (Exception e) {
            Log.w(TAG, "startForeground failed", e);
        }
        thread = new HandlerThread("yls-poll");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!AppConfig.hasToken(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running && handler != null) {
            running = true;
            handler.removeCallbacks(pollTask);
            handler.post(pollTask);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void pollOnce() {
        SharedPreferences prefs = AppConfig.prefs(this);
        String token = prefs.getString("token", "");
        if (token == null || token.isEmpty()) {
            running = false;
            stopSelf();
            return;
        }
        String base = AppConfig.baseUrl(this);
        ApiClient.Result r = ApiClient.request(base, "/api/deliveries", "GET", null, token);
        if (r.code == 401) {
            AppConfig.clearSession(this);
            Notifier.notifyAuthExpired(this, msgOf(r, "登录已失效，请重新打开 App 登录"));
            running = false;
            stopSelf();
            return;
        }
        if (!r.ok()) {
            Notifier.updateOngoing(this, r.code == 0 ? "网络暂时不可用，正在重试…" : "服务器暂时不可用（" + r.code + "），正在重试…");
            return;
        }
        JSONArray items = r.json().optJSONArray("items");
        if (items == null) return;

        Set<String> current = new HashSet<>();
        JSONArray fresh = new JSONArray();
        boolean hasKnown = prefs.contains("known_ids");
        Set<String> known = hasKnown ? new HashSet<>(prefs.getStringSet("known_ids", new HashSet<String>())) : new HashSet<String>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            String key = String.valueOf(o.optLong("id", -1));
            current.add(key);
            if (hasKnown && !known.contains(key)) fresh.put(o);
        }
        prefs.edit().putStringSet("known_ids", current).apply();
        for (int i = 0; i < fresh.length(); i++) {
            JSONObject o = fresh.optJSONObject(i);
            if (o != null) Notifier.notifyNewOrder(this, o);
        }
        Notifier.updateOngoing(this, current.isEmpty() ? "暂无待处理订单 · 每 20 秒自动检查" : "待处理 " + current.size() + " 单 · 每 20 秒自动检查");

        // 自动续期：每 12 小时最多尝试一次
        long now = System.currentTimeMillis();
        long last = prefs.getLong("last_refresh", 0L);
        if (now - last > REFRESH_MS) {
            ApiClient.Result rr = ApiClient.request(base, "/api/courier/refresh", "POST", new JSONObject(), token);
            if (rr.code == 401) {
                AppConfig.clearSession(this);
                Notifier.notifyAuthExpired(this, "登录已过期，请重新打开 App 登录");
                running = false;
                stopSelf();
                return;
            }
            if (rr.ok()) {
                String nt = rr.json().optString("token", "");
                if (!nt.isEmpty()) {
                    prefs.edit().putString("token", nt).putLong("last_refresh", now).apply();
                }
            } else {
                prefs.edit().putLong("last_refresh", now).apply();
            }
        }
    }

    private static String msgOf(ApiClient.Result r, String fallback) {
        String m = r.json().optString("error", "");
        return m.isEmpty() ? fallback : m;
    }
}
