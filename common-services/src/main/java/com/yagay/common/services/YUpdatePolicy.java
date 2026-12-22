package com.yagay.common.services;

import java.util.*;

/** Explicit owner-provided release metadata. No download, installation or version downgrade is implicit. */
public final class YUpdatePolicy {
    private YUpdatePolicy(){}
    public record Version(int major,int minor,int patch) implements Comparable<Version>{
        public Version{if(major<0||minor<0||patch<0)throw new IllegalArgumentException("version");}
        public static Version parse(String text){
            if(text==null||!text.matches("v?[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}"))throw new IllegalArgumentException("numeric release version");
            String[] pieces=text.replaceFirst("^v","").split("\\.");
            return new Version(Integer.parseInt(pieces[0]),Integer.parseInt(pieces[1]),Integer.parseInt(pieces[2]));
        }
        @Override public int compareTo(Version other){
            int c=Integer.compare(major,other.major);if(c==0)c=Integer.compare(minor,other.minor);return c==0?Integer.compare(patch,other.patch):c;
        }
    }
    public enum State{CURRENT,AVAILABLE,INCOMPATIBLE,COMPATIBILITY_UNKNOWN,NO_RELEASE}
    public record Release(Version version,boolean prerelease,Integer minApi,Version minCommon,String notes,String page){
        public Release{
            Objects.requireNonNull(version);Objects.requireNonNull(notes);Objects.requireNonNull(page);
            if(minApi!=null&&(minApi<1||minApi>1000)||notes.length()>32768||page.length()>2048)throw new IllegalArgumentException("release metadata");
        }
    }
    public record Decision(State state,Release release){}
    public static Decision choose(Version installed,Version common,int api,boolean includePrerelease,Collection<Release> releases){
        if(releases.size()>100||api<1)throw new IllegalArgumentException("release limits");
        Release newest=null;
        for(Release release:releases)if((includePrerelease||!release.prerelease())&&(newest==null||release.version().compareTo(newest.version())>0))newest=release;
        if(newest==null)return new Decision(State.NO_RELEASE,null);
        if(newest.version().compareTo(installed)<=0)return new Decision(State.CURRENT,newest);
        if(newest.minApi()!=null&&api<newest.minApi()||newest.minCommon()!=null&&common.compareTo(newest.minCommon())<0)return new Decision(State.INCOMPATIBLE,newest);
        if(newest.minApi()==null||newest.minCommon()==null)return new Decision(State.COMPATIBILITY_UNKNOWN,newest);
        return new Decision(State.AVAILABLE,newest);
    }
}
