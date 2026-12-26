package com.yagay.common.gradle;

public final class ContractTest {
    public static void main(String[] args){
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
        System.out.println("YCommon Gradle contract passed");
    }
}
