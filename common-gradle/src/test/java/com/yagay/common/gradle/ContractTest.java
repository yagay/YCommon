package com.yagay.common.gradle;

public final class ContractTest {
    public static void main(String[] args) throws Exception {
        var s=ProjectSpec.parse("[project]\nid=\"demo\"\nprofile=\"hook\"\n[sdk]\nversion=\"0.10.0\"\n[plugin]\ngenerateManifest=true\nentry=\"org.demo.MainActivity\"\nhosts=\"org.demo.host\"\nautoHost=true\nrepository=\"demo/project\"\n","0.10.0");
        assert s.modules().contains("hook")&&!s.modules().contains("compose");
        var xml=ManifestFragment.xml(s);
        assert xml.contains("org.demo.MainActivity")&&xml.contains("org.demo.host")&&xml.contains("${applicationId}.YCommonPluginEntry");
        assert xml.contains("MANAGER_ENTRY")&&xml.contains("AUTO_HOST_DISCOVERY")&&xml.contains("demo/project");
        assert !xml.contains("com.yagay.YSuite");
        assert !xml.contains("PluginLauncher");
        String bare="[project]\nid=\"demo\"\n[sdk]\nversion=\"0.10.0\"\n[plugin]\ngenerateManifest=true\n";
        var optIn=ProjectSpec.parse(bare+"entry=\"org.demo.MainActivity\"\nautoHost=true\nlauncherIcons=true\n","0.10.0");
        var generated=ManifestFragment.xml(optIn);
        assert generated.contains("${applicationId}.PluginLauncher");
        assert generated.contains("android:exported=\"true\" android:enabled=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN") : "Plugin launcher should be enabled by default";
        assert generated.contains("${applicationId}.YCommonPluginEntry");
        assert generated.contains("YPluginLauncherActivity");
        assert generated.contains("com.yagay.ycommon.PLUGIN_LAUNCHER_ICONS");
        String stub="<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">%s</manifest>";
        ManifestFragment.requireNoManualLauncher(stub.formatted("<queries><intent><category android:name=\"android.intent.category.LAUNCHER\"/></intent></queries>"));
        try {
            ManifestFragment.requireNoManualLauncher(stub.formatted("<application><activity><intent-filter><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application>"));
            throw new AssertionError("Second desktop launcher accepted");
        } catch(IllegalArgumentException expected){}

        try { ProjectSpec.parse(bare+"launcherIcons=true\n","0.10.0"); throw new AssertionError("Launcher controls require an entry"); }
        catch(IllegalArgumentException expected){}

        try{ProjectSpec.parse("[project]\nid=\"demo\"\n[sdk]\nversion=\"0.9.0\"","0.10.0");throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("YCommon Gradle contract passed");
    }
}
