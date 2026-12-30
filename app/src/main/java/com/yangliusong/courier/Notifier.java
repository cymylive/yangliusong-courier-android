package com.yangliusong.courier;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** 通知：新订单高优先级（响铃 + 震动），后台服务低优先级常驻通知。 */
final class Notifier {
    static final String CHANNEL_ORDERS = "yls_orders";
    static final String CHANNEL_SERVICE = "yls_service";
    static final int SERVICE_NOTIFICATION_ID = 100;

    private Notifier() {}

    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (nm.getNotificationChannel(CHANNEL_ORDERS) == null) {
                NotificationChannel orders = new NotificationChannel(CHANNEL_ORDERS, "新配送订单提醒", NotificationManager.IMPORTANCE_HIGH);
                orders.setDescription("有新订单指派给您时响铃并震动提醒");
                orders.enableVibration(true);
                orders.setVibrationPattern(new long[]{0, 400, 200, 400});
                orders.enableLights(true);
                orders.setLightColor(Color.parseColor("#1C6B49"));
                orders.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                orders.setSound(Settings.System.DEFAULT_NOTIFICATION_URI, attrs);
                nm.createNotificationChannel(orders);
            }
            if (nm.getNotificationChannel(CHANNEL_SERVICE) == null) {
                NotificationChannel service = new NotificationChannel(CHANNEL_SERVICE, "后台盯单服务", NotificationManager.IMPORTANCE_LOW);
                service.setDescription("保持 App 在后台检查新配送订单，不会发出提醒音");
                service.setShowBadge(false);
                nm.createNotificationChannel(service);
            }
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent openApp(Context c, int requestCode, boolean fromNotification) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (fromNotification) i.putExtra("from_notification", true);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, requestCode, i, flags);
    }

    static Notification ongoing(Context c, String text) {
        ensureChannels(c);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, CHANNEL_SERVICE);
        else b = new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_yls)
                .setContentTitle("杨柳送配送 · 正在为您盯单")
                .setContentText(text)
                .setContentIntent(openApp(c, 0, false))
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_LOW);
        return b.build();
    }

    static void updateOngoing(Context c, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(SERVICE_NOTIFICATION_ID, ongoing(c, text));
        } catch (Exception ignored) {
        }
    }

    static void notifyNewOrder(Context c, JSONObject o) {
        ensureChannels(c);
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            int id = 1000 + (int) (o.optLong("id", 0) % 100000000);
            String buyer = o.optString("buyer_name", "买家");
            double amount = o.optDouble("total_amount", 0);
            boolean due = "线下付款".equals(o.optString("payment_method", "")) && !"已收款".equals(o.optString("payment_status", ""));
            int count = 0;
            StringBuilder names = new StringBuilder();
            JSONArray items = o.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    double qty = it.optDouble("quantity", 0);
                    count += (int) Math.round(qty);
                    if (names.length() > 0) names.append("、");
                    if (names.length() < 30) {
                        names.append(it.optString("product_name", "")).append("×").append(fmt(qty)).append(it.optString("unit", ""));
                    }
                }
            }
            String text = buyer + " · " + (count > 0 ? count + " 件 · " : "") + "¥"
                    + String.format(Locale.CHINA, "%.2f", amount) + (due ? "（货到应收）" : "（已支付）");
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, CHANNEL_ORDERS);
            else b = new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat_yls)
                    .setContentTitle("🔔 新配送订单")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text + (names.length() > 0 ? "\n" + names : "") + "\n点击打开杨柳送配送单"))
                    .setContentIntent(openApp(c, id, true))
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setWhen(System.currentTimeMillis())
                    .setShowWhen(true);
            if (Build.VERSION.SDK_INT < 26) {
                b.setDefaults(Notification.DEFAULT_ALL).setPriority(Notification.PRIORITY_HIGH);
            }
            nm.notify(id, b.build());
        } catch (Exception ignored) {
        }
    }

    static void notifyAuthExpired(Context c, String message) {
        ensureChannels(c);
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, CHANNEL_ORDERS);
            else b = new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat_yls)
                    .setContentTitle("配送员登录已失效")
                    .setContentText(message != null && !message.isEmpty() ? message : "请重新打开 App 登录")
                    .setContentIntent(openApp(c, 99, true))
                    .setAutoCancel(true);
            if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL).setPriority(Notification.PRIORITY_HIGH);
            nm.notify(999, b.build());
        } catch (Exception ignored) {
        }
    }

    private static String fmt(double q) {
        if (Math.abs(q - Math.rint(q)) < 0.0001) return String.valueOf((long) Math.rint(q));
        return String.valueOf(q);
    }
}
