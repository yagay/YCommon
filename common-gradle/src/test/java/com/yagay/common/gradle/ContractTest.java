package com.yagay.common.gradle;

public final class ContractTest {
    public static void main(String[] args)throws Exception{
        var s=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook\"\n[sdk]\nversion=\"0.10.0\"\n[plugin]\ngenerateManifest=true\nentry=\"org.demo.MainActivity\"\nhosts=\"org.demo.host\"\nautoHost=true\nrepository=\"demo/project\"\n","0.10.0");
        assert s.modules().contains("hook")&&!s.modules().contains("compose");
        var xml=ManifestFragment.xml(s);
        assert xml.contains("org.demo.MainActivity")&&xml.contains("org.demo.host")&&xml.contains("${applicationId}.YCommonPluginEntry");
        assert xml.contains("MANAGER_ENTRY")&&xml.contains("AUTO_HOST_DISCOVERY")&&xml.contains("demo/project");
        assert !xml.contains("com.yagay.YSuite");
        try{ProjectSpec.parse("[project]\nid=\"demo\"\n[sdk]\nversion=\"0.9.0\"","0.10.0");throw new AssertionError();}catch(IllegalArgumentException expected){}
        var modern=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook-modern\"\n[sdk]\nversion=\"1.0.0-rc.1\"","1.0.0-rc.1");
        assert modern.modules().equals(java.util.Set.of("core","hook","hook-modern","dexkit"));
        try{ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook-modern\"\n[sdk]\nversion=\"1.0.0-rc.1\"\n[modules]\nhook=false","1.0.0-rc.1");throw new AssertionError();}catch(IllegalArgumentException expected){}
        var full=ProjectSpec.parse("[project]\nid=\"hosted\"\nprofile=\"hosted-full\"\n[sdk]\nversion=\"1.0.0-rc.4\"","1.0.0-rc.4");
        assert full.modules().size()==14&&full.modules().containsAll(java.util.Set.of("core","ui","hook","hook-modern","dexkit","media","services","web","androidx","compose","files","sync","security","package"));
        var filesProfile=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"files\"\n[sdk]\nversion=\"1.0.0-rc.46\"","1.0.0-rc.46");
        assert filesProfile.modules().containsAll(java.util.Set.of("core","services","files"));
        var extended=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"extended\"\n[sdk]\nversion=\"1.0.0-rc.46\"","1.0.0-rc.46");
        assert extended.modules().containsAll(java.util.Set.of("files","sync","security","package"));
        try{ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"standard\"\n[sdk]\nversion=\"1.0.0-rc.46\"\n[modules]\nfiles=true","1.0.0-rc.46");}catch(IllegalArgumentException expected){}
        try{ProjectSpec.parse("[project]\nid=\"hosted\"\nprofile=\"hosted-full\"\n[sdk]\nversion=\"1.0.0-rc.4\"\n[modules]\nmedia=false","1.0.0-rc.4");throw new AssertionError();}catch(IllegalArgumentException expected){}
        var launcher=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook\"\n[sdk]\nversion=\"1.0.0-rc.19\"\n[plugin]\ngenerateManifest=true\nentry=\"org.demo.MainActivity\"\nlauncherIcons=true\n","1.0.0-rc.19");
        assert launcher.launcherIcons();
        var launcherXml=ManifestFragment.xml(launcher);
        assert launcherXml.contains("PLUGIN_LAUNCHER_ICONS")&&launcherXml.contains("YPluginLauncherActivity")&&launcherXml.contains("${applicationId}.PluginLauncher")&&launcherXml.contains("android.intent.category.LAUNCHER");
        try{ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook\"\n[sdk]\nversion=\"1.0.0-rc.19\"\n[plugin]\nlauncherIcons=true\n","1.0.0-rc.19");throw new AssertionError();}catch(IllegalArgumentException expected){}
        ManifestFragment.requireNoManualLauncher("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><application><activity android:name=\".Main\"/></application></manifest>");
        try{ManifestFragment.requireNoManualLauncher("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><application><activity android:name=\".Main\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application></manifest>");throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{ManifestFragment.requireNoManualLauncher("not xml");throw new AssertionError();}catch(java.io.IOException expected){}
        try{ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"minimal\"\n[sdk]\nversion=\"1.0.0-rc.46\"\n[modules]\nweb=true","1.0.0-rc.46");
            throw new AssertionError("web must require compose, ui and services");}catch(IllegalArgumentException expected){}
        var web=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"minimal\"\n[sdk]\nversion=\"1.0.0-rc.46\"\n[modules]\nweb=true\ncompose=true\nui=true\nservices=true","1.0.0-rc.46");
        assert web.modules().size()==5;
        var runtime=new java.util.ArrayList<SdkIntegrationContract.Coordinate>();
        for(String m:modern.modules())runtime.add(new SdkIntegrationContract.Coordinate("com.yagay.ycommon","common-"+m,modern.version()));
        SdkIntegrationContract.validateRuntime(modern,runtime);
        runtime.add(new SdkIntegrationContract.Coordinate("io.github.libxposed","api","102.0.0"));
        try{SdkIntegrationContract.validateRuntime(modern,runtime);throw new AssertionError("framework packaged");}catch(IllegalArgumentException expected){}
        SdkIntegrationContract.validateCompile(modern,runtime);
        runtime.set(runtime.size()-1,new SdkIntegrationContract.Coordinate("io.github.libxposed","api","103.0.0"));
        try{SdkIntegrationContract.validateCompile(modern,runtime);throw new AssertionError("wrong resolved API");}catch(IllegalArgumentException expected){}
        runtime.remove(runtime.size()-1);
        try{SdkIntegrationContract.validateCompile(modern,runtime);throw new AssertionError("missing API");}catch(IllegalArgumentException expected){}
        runtime.add(new SdkIntegrationContract.Coordinate("com.yagay.ycommon","common-ui",modern.version()));
        try{SdkIntegrationContract.validateRuntime(modern,runtime);throw new AssertionError("undeclared SDK module");}catch(IllegalArgumentException expected){}
        System.out.println("YCommon Gradle contract passed");
    }
}
