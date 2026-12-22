package com.yagay.template;

import android.app.Application;
import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.YCommonAndroid;

public final class YApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        YCommonAndroid.init(this, new YCommon.Options("YApp"));
    }
}
