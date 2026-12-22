package com.yagay.common.dexkit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public final class YDexKitBackendTest {
    @Test public void loadFailureIsNotCached(){
        AtomicInteger loads=new AtomicInteger();
        var backend=new YDexKitBackend(()->{loads.incrementAndGet();throw new UnsatisfiedLinkError("fixture");});
        assertEquals("dexkit-typed:2.3.0",backend.identity());
        assertThrows(UnsatisfiedLinkError.class,()->backend.open("fixture.apk"));
        assertThrows(UnsatisfiedLinkError.class,()->backend.open("fixture.apk"));
        assertEquals(2,loads.get());
    }
}
