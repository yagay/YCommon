package com.yagay.hook;
public final class OptionalPlaybackSampleTest {
    public static void main(String[] args){
        if(!PlaybackSample.exact(0,1)||PlaybackSample.exact(101,100))throw new AssertionError("sample bounds");
        if(PlaybackSample.displayPosition(1100,1000)!=1000||PlaybackSample.displayPosition(7000,1000)!=-1)throw new AssertionError("display bounds");
        if(PlaybackSample.speedValid(Float.NaN)||PlaybackSample.speedValid(0f)||!PlaybackSample.speedValid(1f))throw new AssertionError("speed bounds");
        System.out.println("OptionalPlaybackSampleTest passed");
    }
}
