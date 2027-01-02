package com.yagay.common.gradle;

import org.gradle.api.*;
import org.gradle.api.artifacts.*;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

/** Build-only plugin. Consumer keeps its own AGP, Kotlin and repository configuration. */
public final class YCommonAndroidPlugin implements Plugin<Project> {
    @Override public void apply(Project project){
        project.getPluginManager().withPlugin("com.android.application", ignored -> configure(project));
        project.afterEvaluate(p->{if(!p.getPlugins().hasPlugin("com.android.application"))throw new GradleException("YCommon requires Android application plugin");});
    }
    private void configure(Project p){
        final String ownVersion;
        try(var version=YCommonAndroidPlugin.class.getResourceAsStream("/ycommon-plugin.version")){
            if(version==null)throw new GradleException("Unversioned YCommon plugin; use published artifact");
            ownVersion=new String(version.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim();
        }catch(java.io.IOException e){throw new GradleException("Cannot read plugin version",e);}
        File descriptor=p.file("ycommon.toml");
        if(!descriptor.isFile())descriptor=p.getRootProject().file("ycommon.toml");
        if(!descriptor.isFile())descriptor=p.getRootProject().file("../ycommon.toml");
        final ProjectSpec spec;
        try{spec=ProjectSpec.read(descriptor.toPath(),ownVersion);}
        catch(Exception e){throw new GradleException("Cannot read ycommon.toml",e);}
        String group="com.yagay.ycommon:";
        p.getDependencies().add("implementation",p.getDependencies().platform(group+"common-bom:"+spec.version()));
        for(String m:spec.modules())p.getDependencies().add("implementation",group+"common-"+m+":"+spec.version());
        if(spec.modules().contains("hook-modern"))p.getDependencies().add("compileOnly","io.github.libxposed:api:"+SdkIntegrationContract.XPOSED_VERSION);
        if(spec.profile().equals("hosted-full")){
            // This is the canonical shared runtime universe for both host and plugin compiler.
            p.getDependencies().add("implementation",p.getDependencies().platform("androidx.compose:compose-bom:2026.08.00"));
            for(String coordinate:List.of("androidx.core:core-ktx:1.17.0","androidx.activity:activity-compose:1.13.0",
                "androidx.lifecycle:lifecycle-runtime-compose:2.10.0","org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2",
                "dev.rikka.shizuku:api:13.1.5","dev.rikka.shizuku:provider:13.1.5")){
                p.getDependencies().add("implementation",coordinate);
            }
            p.getTasks().register("ycommonExportHostedClasspath",t->{
                t.setGroup("build");t.setDescription("Export complete resolved host libraries as compile-only plugin SDK");
                var output=p.getLayout().getBuildDirectory().dir("ycommon/hosted-classpath");
                t.getOutputs().dir(output);t.getOutputs().upToDateWhen(task->false);
                t.doLast(task->{
                    Configuration runtime=p.getConfigurations().getByName("debugRuntimeClasspath");
                    try{HostedClasspath.export(runtime,output.get().getAsFile().toPath(),spec);}
                    catch(java.io.IOException e){throw new GradleException("Cannot export hosted SDK",e);}
                });
            });
        }
        if(spec.generatedManifest()){
            final File sourceManifest=p.file("src/main/AndroidManifest.xml");
            final File aar=p.getLayout().getBuildDirectory().file("generated/ycommon/integration.aar").get().getAsFile();
            var generate=p.getTasks().register("generateYCommonManifest",t->{
                t.getInputs().property("manifest",ManifestFragment.xml(spec));t.getInputs().file(sourceManifest);
                t.getOutputs().file(aar);
                t.doLast(task->{try{
                    String raw=Files.readString(sourceManifest.toPath());
                    if(raw.contains("com.yagay.ycommon.PLUGIN_ENTRY")||raw.contains("YPluginRuntimeProvider")||raw.contains("YPluginStatusProvider")||raw.contains("com.yagay.ycommon.HOST_PACKAGES"))
                        throw new GradleException("Existing manual YCommon manifest; use generateManifest=false or remove manual declarations");
                    if(spec.launcherIcons()) ManifestFragment.requireNoManualLauncher(raw);
                    ManifestFragment.write(aar.toPath(),spec);
                }catch(java.io.IOException e){throw new GradleException("Manifest generation failed",e);}});
            });
            p.getDependencies().add("implementation",p.files(aar).builtBy(generate));
        }
        p.getTasks().register("ycommonDoctor", t->{
            t.setGroup("verification");t.setDescription("Check declared SDK and resolved runtime modules");
            t.doLast(task->{
                inspectAndroid(p);
                if(p.getRootProject().file("gradle/ycommon-runtime.gradle").isFile()||p.getRootProject().file("common-independent.lock.json").isFile()||
                    p.getRootProject().file("ycommon-runtime.lock.json").isFile()||p.getRootProject().file("common-independent").isDirectory())
                    throw new GradleException("Legacy source loader present; remove old wiring before using Maven plugin");
                int variants=0;
                for(Configuration c:p.getConfigurations())if(c.isCanBeResolved()&&c.getName().endsWith("RuntimeClasspath")&&!c.getName().matches("(?i).*(AndroidTest|UnitTest|TestFixtures)RuntimeClasspath")){
                    variants++;
                    try{
                        SdkIntegrationContract.validateRuntime(spec,resolved(c));
                        String compileName=c.getName().substring(0,c.getName().length()-"RuntimeClasspath".length())+"CompileClasspath";
                        Configuration compile=p.getConfigurations().findByName(compileName);
                        if(compile==null||!compile.isCanBeResolved())throw new IllegalArgumentException("Missing Android compile classpath "+compileName);
                        SdkIntegrationContract.validateCompile(spec,resolved(compile));
                    }catch(IllegalArgumentException error){throw new GradleException(c.getName()+": "+error.getMessage(),error);}
                }
                if(variants==0)throw new GradleException("No Android runtime classpath");
                p.getLogger().lifecycle("YCommon doctor: {} SDK {} modules {} variants {}",spec.id(),spec.version(),spec.modules(),variants);
            });
        });
    }
    private static List<SdkIntegrationContract.Coordinate> resolved(Configuration c){
        var result=c.getIncoming().getResolutionResult();
        for(var dependency:result.getAllDependencies()){
            if(dependency instanceof org.gradle.api.artifacts.result.UnresolvedDependencyResult unresolved)
                throw new GradleException("Cannot resolve "+unresolved.getRequested()+" in "+c.getName(),unresolved.getFailure());
        }
        List<SdkIntegrationContract.Coordinate> coordinates=new ArrayList<>();
        result.getAllComponents().forEach(component->{
            var m=component.getModuleVersion();
            if(m!=null)coordinates.add(new SdkIntegrationContract.Coordinate(m.getGroup(),m.getName(),m.getVersion()));
        });
        return coordinates;
    }
    private static Object call(Object target,String name)throws ReflectiveOperationException{
        Method m=target.getClass().getMethod(name);return m.invoke(target);
    }
    private static void inspectAndroid(Project p){
        try{
            Object android=p.getExtensions().getByName("android");
            Object min=call(call(android,"getDefaultConfig"),"getMinSdk");
            if(!(min instanceof Number)||((Number)min).intValue()<29)throw new GradleException("YCommon requires minSdk >= 29 (do not silently raise it)");
            Object compile=call(android,"getCompileSdk");
            if(!(compile instanceof Number)||((Number)compile).intValue()<37)throw new GradleException("YCommon standard toolchain requires compileSdk >= 37");
        }catch(ReflectiveOperationException e){throw new GradleException("Unsupported AGP DSL; review minSdk/compileSdk manually",e);}
    }
}
