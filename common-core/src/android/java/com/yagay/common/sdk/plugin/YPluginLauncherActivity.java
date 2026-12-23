package com.yagay.common.sdk.plugin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.Toast;
import com.yagay.common.sdk.window.YSafeActivity;

/** The app owns its alias; a different signer can only open this user confirmation. */
public final class YPluginLauncherActivity extends YSafeActivity {
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(YPluginRuntime.wrap(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        var request=getIntent();
        var auth=YPluginLauncherIcons.authority(this,getCallingPackage()); // OS supplied, never an extra
        if(auth==YPluginLauncherIcons.Authority.DENY||request==null||
                !YPluginLauncherIcons.REQUEST.equals(request.getAction())||
                !request.hasExtra(YPluginLauncherIcons.EXTRA_SHOWN)){finish();return;}
        boolean shown=request.getBooleanExtra(YPluginLauncherIcons.EXTRA_SHOWN,false);
        Boolean current=YPluginLauncherIcons.current(this,getPackageName());
        if(current==null){finish();return;}
        if(current==shown){setResult(Activity.RESULT_OK);finish();return;}
        if(auth==YPluginLauncherIcons.Authority.DIRECT){applyChange(shown);return;}
        CharSequence label=getApplicationInfo().loadLabel(getPackageManager());
        var dialog=new AlertDialog.Builder(this)
                .setTitle(text(shown?"yc_show_desktop_icon":"yc_hide_desktop_icon",shown?"Show home screen icon":"Hide home screen icon"))
                .setMessage(text(shown?"yc_confirm_show_desktop_icon":"yc_confirm_hide_desktop_icon",
                    shown?"Show the home screen icon for %1$s?":"Hide the home screen icon for %1$s?",label))
                .setPositiveButton(android.R.string.ok,(d,w)->applyChange(shown))
                .setNegativeButton(android.R.string.cancel,(d,w)->finish()).setOnCancelListener(d->finish()).create();
        dialog.show();
        var approve=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        approve.setFilterTouchesWhenObscured(true);
        approve.setOnTouchListener((v,e)->(e.getFlags()&MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)!=0);
    }
    private void applyChange(boolean shown){
        if(YPluginLauncherIcons.setLocal(this,shown))setResult(Activity.RESULT_OK);
        else Toast.makeText(this,text("yc_desktop_icon_failed","Could not change the home screen icon"),Toast.LENGTH_LONG).show();
        finish();
    }
    private String text(String id,String fallback,Object... args){
        int res=getResources().getIdentifier(id,"string",getPackageName());
        return res==0?String.format(java.util.Locale.ROOT,fallback,args):getString(res,args);
    }
}
