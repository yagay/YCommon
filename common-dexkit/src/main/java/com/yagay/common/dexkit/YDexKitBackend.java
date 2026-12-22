package com.yagay.common.dexkit;

import com.yagay.hook.dex.DexCore;
import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.result.MethodData;
import java.util.Objects;

/** Typed DexKit integration. Loading JNI is explicit, on the owner's worker and classloader. */
public final class YDexKitBackend implements DexCore.Backend {
    public static final String VERSION="2.3.0";
    private final Runnable nativeLoader;
    private boolean loaded;
    public YDexKitBackend(){this(()->System.loadLibrary("dexkit"));}
    /** Optional owner-provided native loading strategy; failure is never recorded as ready. */
    public YDexKitBackend(Runnable nativeLoader){this.nativeLoader=Objects.requireNonNull(nativeLoader);}
    private synchronized void ensureLoaded(){if(!loaded){nativeLoader.run();loaded=true;}}
    @Override public String identity(){return "dexkit-typed:"+VERSION;}
    @Override public DexCore.Session open(String apk){
        Objects.requireNonNull(apk);ensureLoaded();
        return new NativeSession(Objects.requireNonNull(DexKitBridge.create(apk)));
    }
    private static final class NativeSession implements DexCore.Session {
        private DexKitBridge bridge;
        NativeSession(DexKitBridge bridge){this.bridge=bridge;}
        @Override public synchronized Iterable<?> find(Object query){
            if(bridge==null)throw new IllegalStateException("DexKit session closed");
            if(!(query instanceof FindMethod method))throw new IllegalArgumentException("FindMethod required");
            return bridge.findMethod(method);
        }
        @Override public synchronized String descriptor(Object data){
            if(bridge==null)throw new IllegalStateException("DexKit session closed");
            if(!(data instanceof MethodData method))throw new IllegalArgumentException("MethodData required");
            return method.getDescriptor();
        }
        @Override public synchronized void close(){
            if(bridge!=null){bridge.close();bridge=null;}
        }
    }
}
