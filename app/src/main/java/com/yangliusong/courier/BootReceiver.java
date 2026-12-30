package com.yangliusong.courier;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 手机重启或 App 覆盖安装后，如果已登录则自动恢复后台盯单。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent != null && AppConfig.hasToken(context)) PollService.start(context);
        } catch (Exception ignored) {
        }
    }
}
