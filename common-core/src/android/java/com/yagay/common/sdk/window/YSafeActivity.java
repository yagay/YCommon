package com.yagay.common.sdk.window;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

/** Default base for new fullscreen-window (NoActionBar) native applications.
 * Compose/immersive/custom-inset screens can opt out and use their own inset owner. */
public class YSafeActivity extends Activity {
    /** Return false for an activity intentionally handling its own window insets. */
    protected boolean useSafeSystemInsets(){return true;}
    private View bound;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(useSafeSystemInsets())YWindowInsets.prepare(getWindow());
    }
    private void bindContent(){
        if(!useSafeSystemInsets())return;
        View content=findViewById(android.R.id.content);
        if(content==null)return;
        if(bound!=null&&bound!=content)YWindowInsets.unbind(bound);
        bound=content;
        YWindowInsets.bind(content);
        refreshSafeSystemBars();
    }
    @Override public void setContentView(int layoutResId){super.setContentView(layoutResId);bindContent();}
    @Override public void setContentView(View view){super.setContentView(view);bindContent();}
    @Override public void setContentView(View view,ViewGroup.LayoutParams params){super.setContentView(view,params);bindContent();}
    @Override public void addContentView(View view,ViewGroup.LayoutParams params){super.addContentView(view,params);bindContent();}
    /** Call after a runtime theme change if the Activity is not recreated. */
    protected final void refreshSafeSystemBars(){
        if(bound!=null)YWindowInsets.appearance(getWindow(),YWindowInsets.darkSurface(bound));
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus)refreshSafeSystemBars();
    }
    @Override protected void onDestroy(){
        if(bound!=null){YWindowInsets.unbind(bound);bound=null;}
        super.onDestroy();
    }
}
