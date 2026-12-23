package com.yagay.common.sdk.plugin;

import com.yagay.common.sdk.window.YSafeActivity;
import android.content.Context;
import android.os.*;
import android.widget.*;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import com.yagay.common.sdk.locale.*;
import com.yagay.common.sdk.YCommonAndroid;
import com.yagay.common.sdk.diagnostic.YDiagnosticSnapshot;
import java.util.*;

/** User-driven local integration settings; exports no commands or data. */
public final class YPluginSettingsActivity extends YSafeActivity {
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(YPluginRuntime.supported()?new YLocaleManager(base).wrap(base):base);}
    private String t(String name,String fallback){int id=getResources().getIdentifier(name,"string",getPackageName());return id==0?fallback:getString(id);}
    private int dp(int value){return (int)(getResources().getDisplayMetrics().density*value+0.5f);}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(20),dp(20),dp(20));
        ScrollView scroll=new ScrollView(this);scroll.addView(content);setContentView(scroll);
        setTitle("YCommon");
        if(getActionBar()==null){TextView title=new TextView(this);title.setText("YCommon");title.setTextSize(22);content.addView(title);}
        if(!YPluginRuntime.supported()){TextView msg=new TextView(this);msg.setText("Android 10+");content.addView(msg);return;}
        YLocaleManager manager=new YLocaleManager(this);
        Switch managed=new Switch(this);managed.setText(t("yc_sync_language","Sync plugin language"));
        managed.setChecked(YPluginRuntime.managesLanguage(this));content.addView(managed);
        managed.setOnCheckedChangeListener((b,enabled)->{YPluginRuntime.setManagesLanguage(this,enabled);if(enabled)YPluginRuntime.refresh(this);});
        Button language=new Button(this);language.setText(t("yc_app_language","App language")+": "+manager.localChoice());content.addView(language);
        language.setOnClickListener(v->{
            List<String> choices=new ArrayList<>();choices.add(YLocalePolicy.INHERIT);choices.add(YLocalePolicy.SYSTEM);choices.addAll(YLocalePolicy.LANGUAGES);
            String[] names=new String[choices.size()];
            for(int i=0;i<names.length;i++){String choice=choices.get(i);names[i]=YLocalePolicy.INHERIT.equals(choice)?t("yc_inherit","Follow host"):
                YLocalePolicy.SYSTEM.equals(choice)?t("yc_system","Follow system"):YLocalePolicy.displayName(choice,Locale.forLanguageTag(choice));}
            new AlertDialog.Builder(this).setTitle(t("yc_app_language","App language")).setSingleChoiceItems(names,choices.indexOf(manager.localChoice()),(d,i)->{
                manager.setLocalChoice(choices.get(i));YPluginRuntime.setManagesLanguage(this,true);YPluginRuntime.refresh(this);d.dismiss();recreate();
            }).show();
        });
        Boolean shown=YPluginLauncherIcons.current(this,getPackageName());
        if(shown!=null) {
            Switch desktop=new Switch(this);
            desktop.setText(t("yc_desktop_icon","Home screen icon"));
            desktop.setChecked(shown);
            desktop.setOnClickListener(v->{
                boolean desired=desktop.isChecked();
                if(!YPluginLauncherIcons.setLocal(this,desired)) {
                    desktop.setChecked(!desired);
                    Toast.makeText(this,t("yc_desktop_icon_failed","Could not change the home screen icon"),Toast.LENGTH_LONG).show();
                }
            });
            content.addView(desktop);
        }
        TextView diagnostics=new TextView(this);diagnostics.setTextIsSelectable(true);
        try{diagnostics.setText(YDiagnosticSnapshot.collect(YCommonAndroid.get(),null).toString());}
        catch(RuntimeException unavailable){diagnostics.setText(t("yc_unknown","Unknown"));}
        content.addView(diagnostics);
        TextView peers=new TextView(this);peers.setText(t("yc_event_peers","Allowed event peers"));content.addView(peers);
        PackageManager pm=getPackageManager();
        for(String peer:YAndroidPluginPolicy.visiblePeers(this)){
            boolean signed=pm.checkSignatures(peer,getPackageName())==PackageManager.SIGNATURE_MATCH;
            Switch allow=new Switch(this);allow.setText(peer);allow.setChecked(YPluginEventProvider.peerAllowed(this,peer));content.addView(allow);
            allow.setOnCheckedChangeListener((b,checked)->{
                if(checked&&!signed){b.setChecked(false);return;}
                try{YPluginEventProvider.allowPeer(this,peer,checked);}
                catch(RuntimeException denied){b.setOnCheckedChangeListener(null);b.setChecked(YPluginEventProvider.peerAllowed(this,peer));b.setEnabled(false);}
            });
        }
        Button close=new Button(this);close.setText(t("yc_close","Close"));close.setOnClickListener(v->finish());content.addView(close);
    }
}
