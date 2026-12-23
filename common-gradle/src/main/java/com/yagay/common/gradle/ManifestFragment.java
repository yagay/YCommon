package com.yagay.common.gradle;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;

/** A manifest-only AAR merges without editing the consumer's launcher or source tree. */
final class ManifestFragment {
    private static final String P="com.yagay.common.sdk.plugin.", K="com.yagay.ycommon.";
    static String xml(ProjectSpec s) {
        StringBuilder x=new StringBuilder("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"com.yagay.common.integration.generated\">\n<queries>");
        for(String p:s.hosts())x.append("<package android:name=\"").append(p).append("\"/>");
        for(String p:s.peers())if(!s.hosts().contains(p))x.append("<package android:name=\"").append(p).append("\"/>");
        x.append("<intent><action android:name=\"").append(K).append("PLUGIN_ENTRY\"/></intent>");
        if(s.autoHost())x.append("<intent><action android:name=\"").append(K).append("MANAGER_ENTRY\"/></intent>");
        x.append("</queries><application>");
        meta(x,"HOST_PACKAGES",String.join(",",s.hosts()));meta(x,"EVENT_PEERS",String.join(",",s.peers()));
        meta(x,"LOCALE_HOST",Boolean.toString(s.localeHost()));meta(x,"PROJECT_ID",s.id());meta(x,"AUTO_HOST_DISCOVERY",Boolean.toString(s.autoHost()));
        provider(x,P+"YPluginRuntimeProvider","ycommon.runtime",false);
        if(s.localeHost())provider(x,"com.yagay.common.sdk.locale.YLocaleHostProvider","ycommon.locale",true);
        if(!s.entry().isEmpty()){
            provider(x,P+"YPluginStatusProvider","ycommon.plugin.status",true);
            provider(x,P+"YPluginEventProvider","ycommon.plugin.events",true);
            x.append("<activity android:name=\"").append(P).append("YPluginSettingsActivity\" android:exported=\"true\" android:label=\"@string/yc_settings\" android:theme=\"@android:style/Theme.DeviceDefault.NoActionBar\"/>");
            x.append("<activity-alias android:name=\"${applicationId}.YCommonPluginEntry\" android:targetActivity=\"").append(s.entry()).append("\" android:exported=\"true\">");
            meta(x,"PLUGIN_ID",s.id()); meta(x,"PLUGIN_PROTOCOL","1");meta(x,"SDK_VERSION",s.version());meta(x,"CAPABILITIES","sdk-status,locale,events");if(!s.repository().isEmpty())meta(x,"REPOSITORY",s.repository());
            x.append("<intent-filter><action android:name=\"").append(K).append("PLUGIN_ENTRY\"/><category android:name=\"android.intent.category.DEFAULT\"/></intent-filter></activity-alias>");
        }
        if(s.launcherIcons()){
            meta(x,"PLUGIN_LAUNCHER_ICONS","true");
            x.append("<activity android:name=\"").append(P).append("YPluginLauncherActivity\" android:exported=\"true\" android:theme=\"@android:style/Theme.DeviceDefault.Dialog.NoActionBar\"/>");
            x.append("<activity-alias android:name=\"${applicationId}.PluginLauncher\" android:targetActivity=\"").append(s.entry())
                .append("\" android:exported=\"true\" android:enabled=\"false\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity-alias>");
        }
        return x.append("</application></manifest>").toString();
    }
    private static void meta(StringBuilder x,String key,String value){x.append("<meta-data android:name=\"").append(K).append(key).append("\" android:value=\"").append(value).append("\"/>");}
    private static void provider(StringBuilder x,String name,String authority,boolean exported){x.append("<provider android:name=\"").append(name).append("\" android:authorities=\"${applicationId}.").append(authority).append("\" android:exported=\"").append(exported).append("\" android:grantUriPermissions=\"false\"/>");}
    static void requireNoManualLauncher(String manifest) throws IOException {
        try {
            var factory=javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
            factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD,"");
            factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
            var xml=factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(manifest)));
            var items=xml.getElementsByTagName("category");
            for(int i=0;i<items.getLength();i++){
                var category=(org.w3c.dom.Element)items.item(i);
                if(!"intent-filter".equals(category.getParentNode().getNodeName()))continue;
                var component=category.getParentNode().getParentNode().getNodeName();
                if(!"activity".equals(component)&&!"activity-alias".equals(component))continue;
                var name=category.getAttributeNS("http://schemas.android.com/apk/res/android","name");
                if(name.equals("android.intent.category.LAUNCHER")||name.equals("android.intent.category.LEANBACK_LAUNCHER"))
                    throw new IllegalArgumentException("Remove the manual launcher before enabling plugin.launcherIcons: YCommon generates it");
            }
        } catch(javax.xml.parsers.ParserConfigurationException|org.xml.sax.SAXException invalid){
            throw new IOException("Cannot inspect the app launcher declaration",invalid);
        }
    }
    static void write(Path output,ProjectSpec s)throws IOException {
        Files.createDirectories(output.getParent());
        ByteArrayOutputStream jar=new ByteArrayOutputStream();try(ZipOutputStream ignored=new ZipOutputStream(jar)){}
        try(ZipOutputStream zip=new ZipOutputStream(Files.newOutputStream(output))){
            put(zip,"AndroidManifest.xml",xml(s).getBytes(StandardCharsets.UTF_8));put(zip,"classes.jar",jar.toByteArray());put(zip,"R.txt",new byte[0]);
        }
    }
    private static void put(ZipOutputStream z,String path,byte[] bytes)throws IOException{ZipEntry e=new ZipEntry(path);e.setTime(0);z.putNextEntry(e);z.write(bytes);z.closeEntry();}
}
