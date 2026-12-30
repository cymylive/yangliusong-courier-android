package com.yangliusong.courier;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** 极简 HTTP 客户端（HttpURLConnection + org.json，无第三方依赖）。 */
final class ApiClient {
    static final class Result {
        final int code;      // 0 表示网络异常
        final String body;
        final String error;

        Result(int code, String body, String error) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.error = error;
        }

        boolean ok() {
            return code >= 200 && code < 300;
        }

        JSONObject json() {
            try {
                return new JSONObject(body);
            } catch (Exception e) {
                return new JSONObject();
            }
        }
    }

    private ApiClient() {}

    static Result request(String baseUrl, String path, String method, JSONObject body, String token) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("User-Agent", "YangLiuSongCourierApp/1.0 (Android)");
            if (token != null && !token.isEmpty()) conn.setRequestProperty("X-Yls-Token", token);
            if (body != null) {
                conn.setDoOutput(true);
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(payload.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload);
                }
            } else if ("POST".equals(method)) {
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(0);
                try (OutputStream os = conn.getOutputStream()) {
                    // 空请求体
                }
            }
            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? conn.getInputStream() : conn.getErrorStream();
            String text = "";
            if (stream != null) {
                try (InputStream in = stream) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    text = new String(out.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new Result(code, text, null);
        } catch (Exception e) {
            String msg = e.getClass().getSimpleName();
            if (e.getMessage() != null && !e.getMessage().isEmpty()) msg += ": " + e.getMessage();
            return new Result(0, "", msg);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
