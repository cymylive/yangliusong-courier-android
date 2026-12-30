package com.yangliusong.courier;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/**
 * 杨柳送配送员 App：
 *  - 原生登录一次，令牌保存在本地（不保存口令），30 天有效且在后台自动续期；
 *  - 登录后 WebView 打开配送员页面（复用现有 /delivery/ 全部功能）；
 *  - 后台前台服务每 20 秒检查新订单并响铃/震动通知。
 */
public class MainActivity extends Activity {
    private static final int REQ_POST_NOTIFICATIONS = 9001;

    private SharedPreferences prefs;
    private FrameLayout root;
    private WebView webView;
    private EditText phoneInput;
    private EditText passwordInput;
    private EditText serverInput;
    private Button loginButton;
    private TextView errorText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = AppConfig.prefs(this);
        Notifier.ensureChannels(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#F4F6F3"));
        setContentView(root);
        if (AppConfig.hasToken(this)) {
            showWebView();
        } else {
            showLogin(null);
        }
    }

    /* ---------------- 登录界面 ---------------- */

    private void showLogin(String message) {
        releaseWebView();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#F4F6F3"));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(32), dp(24), dp(24));
        scroll.addView(box, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_logo);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(78), dp(78));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(logo, logoLp);

        TextView title = new TextView(this);
        title.setText("杨柳送 · 配送员");
        title.setTextSize(25);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Color.parseColor("#123B28"));
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(14);
        box.addView(title, tLp);

        TextView sub = new TextView(this);
        sub.setText("瓮洞镇农产品平台 · 来单提醒");
        sub.setTextSize(13);
        sub.setTextColor(Color.parseColor("#6E7C73"));
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(4);
        sLp.bottomMargin = dp(22);
        box.addView(sub, sLp);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(rounded(Color.WHITE, 0xFFE4EAE5, 16));
        card.setElevation(dp(2));
        box.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        phoneInput = makeInput("请输入管理员分配的手机号", InputType.TYPE_CLASS_PHONE, prefs.getString("last_phone", ""));
        addField(card, "配送员手机号", phoneInput, 0);

        passwordInput = makeInput("请输入登录口令", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "");
        addField(card, "登录口令", passwordInput, 12);

        serverInput = makeInput("http://132.232.154.44", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, AppConfig.baseUrl(this));
        addField(card, "服务器地址（一般无需修改）", serverInput, 12);

        loginButton = new Button(this);
        loginButton.setText("登录并开启订单提醒");
        loginButton.setAllCaps(false);
        loginButton.setTextSize(16);
        loginButton.setTypeface(null, Typeface.BOLD);
        loginButton.setTextColor(Color.WHITE);
        loginButton.setBackground(rounded(Color.parseColor("#1C6B49"), Color.parseColor("#1C6B49"), 12));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        bLp.topMargin = dp(18);
        card.addView(loginButton, bLp);
        loginButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doLogin();
            }
        });

        errorText = new TextView(this);
        errorText.setTextSize(13);
        errorText.setTextColor(Color.parseColor("#C9483A"));
        errorText.setVisibility(View.GONE);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = dp(10);
        box.addView(errorText, eLp);
        if (message != null && !message.isEmpty()) {
            errorText.setText(message);
            errorText.setVisibility(View.VISIBLE);
        }

        TextView note = new TextView(this);
        note.setText("登录一次后长期有效：App 会保存登录状态，并在后台每 20 秒检查一次新订单。有新订单时会响铃并震动提醒，点击通知可直接进入配送页。\n\n首次登录请允许通知权限；若手机在锁屏后收不到提醒，请在系统设置中允许本应用「自启动」并关闭「电池优化 / 省电限制」。");
        note.setTextSize(12.5f);
        note.setTextColor(Color.parseColor("#6E7C73"));
        note.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(18);
        box.addView(note, nLp);

        root.removeAllViews();
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private EditText makeInput(String hint, int inputType, String value) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setInputType(inputType);
        if (value != null && !value.isEmpty()) et.setText(value);
        et.setTextSize(15);
        et.setTextColor(Color.parseColor("#16231C"));
        et.setHintTextColor(Color.parseColor("#9AA69E"));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        et.setBackground(rounded(Color.parseColor("#FAFBF9"), 0xFFDDE5DF, 12));
        return et;
    }

    private void addField(LinearLayout card, String label, EditText input, int topDp) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(12);
        l.setTextColor(Color.parseColor("#6E7C73"));
        l.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = dp(topDp);
        card.addView(l, lLp);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        iLp.topMargin = dp(5);
        card.addView(input, iLp);
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), stroke);
        return g;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setError(String msg) {
        if (errorText != null) {
            errorText.setText(msg);
            errorText.setVisibility(View.VISIBLE);
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    private void doLogin() {
        String base = normalizeBase(serverInput.getText().toString());
        String phone = phoneInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        if (phone.isEmpty() || password.isEmpty()) {
            setError("请填写配送员手机号和登录口令");
            return;
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            setError("服务器地址需以 http:// 或 https:// 开头");
            return;
        }
        loginButton.setEnabled(false);
        loginButton.setText("登录中…");
        errorText.setVisibility(View.GONE);
        hideKeyboard();
        final String fBase = base;
        final String fPhone = phone;
        final String fPassword = password;
        new Thread(new Runnable() {
            @Override
            public void run() {
                JSONObject body = new JSONObject();
                try {
                    body.put("phone", fPhone);
                    body.put("password", fPassword);
                } catch (Exception ignored) {
                }
                final ApiClient.Result r = ApiClient.request(fBase, "/api/courier/login", "POST", body, null);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        loginButton.setEnabled(true);
                        loginButton.setText("登录并开启订单提醒");
                        if (r.ok()) {
                            JSONObject j = r.json();
                            String token = j.optString("token", "");
                            if (token.isEmpty()) {
                                setError("登录返回异常，请稍后重试");
                                return;
                            }
                            JSONObject c = j.optJSONObject("courier");
                            String name = c != null ? c.optString("name", "") : "";
                            String cphone = c != null ? c.optString("phone", fPhone) : fPhone;
                            prefs.edit().putString("base_url", fBase).putString("last_phone", fPhone).apply();
                            AppConfig.saveSession(MainActivity.this, token, name, cphone);
                            passwordInput.setText("");
                            showWebView();
                        } else {
                            String msg = r.json().optString("error", "");
                            if (msg == null || msg.isEmpty()) {
                                msg = r.code == 0 ? ("无法连接服务器：" + r.error) : ("登录失败（HTTP " + r.code + "）");
                            }
                            setError(msg);
                        }
                    }
                });
            }
        }).start();
    }

    /* ---------------- 配送 WebView ---------------- */

    private void showWebView() {
        releaseWebView();
        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " YangLiuSongCourierApp/1.0");
        webView.setBackgroundColor(Color.parseColor("#F4F6F3"));
        webView.addJavascriptInterface(new Bridge(), "YlsAndroid");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) toast("网络连接失败，请检查网络后重试");
            }
        });
        root.removeAllViews();
        root.addView(webView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.loadUrl(AppConfig.baseUrl(this) + "/delivery/");
        PollService.start(this);
        if (prefs.getBoolean("bg_tip_shown", false)) {
            requestNotificationPermissionIfNeeded();
        } else {
            prefs.edit().putBoolean("bg_tip_shown", true).apply();
            new AlertDialog.Builder(this)
                    .setTitle("保持后台接单提醒")
                    .setMessage("请允许通知权限。为了保证后台能持续收到新订单提醒，建议在系统设置中允许「杨柳送配送员」自启动，并关闭电池优化/省电限制（小米、华为、OPPO、vivo 等手机尤其需要注意）。")
                    .setPositiveButton("知道了", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            requestNotificationPermissionIfNeeded();
                        }
                    })
                    .setCancelable(false)
                    .show();
        }
    }

    private void releaseWebView() {
        if (webView != null) {
            try {
                root.removeView(webView);
            } catch (Exception ignored) {
            }
            try {
                webView.removeJavascriptInterface("YlsAndroid");
                webView.stopLoading();
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
    }

    private boolean handleUrl(Uri uri) {
        if (uri == null) return true;
        String scheme = uri.getScheme();
        if ("tel".equalsIgnoreCase(scheme)) {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL, uri));
            } catch (Exception ignored) {
            }
            return true;
        }
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
            Uri base = Uri.parse(AppConfig.baseUrl(this));
            String host = uri.getHost();
            String bhost = base.getHost();
            if (host != null && bhost != null && host.equalsIgnoreCase(bhost)) return false;
            toast("已拦截外部链接：" + host);
            return true;
        }
        return true;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) toast("通知权限未开启，收不到新订单提醒。请到 系统设置 → 应用 → 杨柳送配送员 → 通知 中开启。");
        }
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static String normalizeBase(String s) {
        s = s == null ? "" : s.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** 供配送页 JS 调用的原生桥。 */
    private class Bridge {
        @JavascriptInterface
        public String getToken() {
            return AppConfig.token(MainActivity.this);
        }

        @JavascriptInterface
        public void onLogout() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    doNativeLogout("");
                }
            });
        }

        @JavascriptInterface
        public void onAuthFailed(final String message) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!AppConfig.token(MainActivity.this).isEmpty()) {
                        doNativeLogout(message == null || message.isEmpty() ? "登录已失效，请重新输入口令登录" : message);
                    }
                }
            });
        }
    }

    private void doNativeLogout(String message) {
        final String token = AppConfig.token(this);
        final String base = AppConfig.baseUrl(this);
        AppConfig.clearSession(this);
        PollService.stop(this);
        showLogin(message);
        if (!token.isEmpty()) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    ApiClient.request(base, "/api/courier/logout", "POST", new JSONObject(), token);
                }
            }).start();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("from_notification", false) && webView != null) {
            webView.loadUrl(AppConfig.baseUrl(this) + "/delivery/");
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        releaseWebView();
        super.onDestroy();
    }
}
