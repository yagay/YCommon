package com.yagay.template;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import com.yagay.common.sdk.YCommonAndroid;

public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        var view = new TextView(this);
        view.setText("YCommon: " + YCommonAndroid.get().state());
        setContentView(view);
    }
}
