import com.yagay.common.sdk.concurrent.YTaskScope;
import com.yagay.common.sdk.plugin.*;
import com.yagay.common.sdk.events.YEventBus;
import com.yagay.common.services.YHttpClient;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class YFullSdkTest {
    private static void expect(Class<? extends Throwable> type, Throwing action) throws Exception {
        try { action.run(); } catch(Throwable e) { if(type.isInstance(e))return; throw new AssertionError(e); }
        throw new AssertionError("Expected "+type);
    }
    private interface Throwing { void run() throws Exception; }
    public static void main(String[] args) throws Exception {
        var policy = new YPluginIntegrationPolicy(Arrays.asList("org.example.host"), Collections.emptyList(), false);
        assert policy.acceptsHost("org.example.host");
        assert !policy.acceptsHost("org.example.unrelated");
        assert YPluginIntegrationPolicy.standalone().hosts().isEmpty();
        expect(IllegalArgumentException.class, () -> YPluginIntegrationPolicy.parsePackages("org.example.host,org.example.host"));
        expect(UnsupportedOperationException.class, () -> policy.hosts().add("org.example.other"));
        try (var bus = new YEventBus(2)) { assert bus.since(1).gap(); bus.publish("test","topic","code"); assert !bus.since(1).gap(); }
        var method = String.class.getMethod("length");
        AtomicInteger closes = new AtomicInteger();
        try (var registration = YPhysicalHookRegistrar.install(method,"owner",() -> () -> {
            if (closes.incrementAndGet()==1) throw new IllegalStateException("retry");
        })) {
            expect(IllegalStateException.class, registration::close);
            expect(IllegalStateException.class, () -> YProcessHookLease.acquire(method,"other"));
        }
        assert closes.get()==2;
        try (var lease = YProcessHookLease.acquire(method,"other")) {}
        expect(YPhysicalHookRegistrar.NotInstalledException.class, () ->
            YPhysicalHookRegistrar.install(method,"owner",() -> {throw new YPhysicalHookRegistrar.NotInstalledException("no hook",null);}));
        try (var lease = YProcessHookLease.acquire(method,"other")) {}
        CountDownLatch entered = new CountDownLatch(1);
        YTaskScope scope = new YTaskScope("regression",1,1);
        try {
            Future<?> running = scope.submit(() -> {entered.countDown(); new CountDownLatch(1).await(); return null;});
            assert entered.await(5,TimeUnit.SECONDS);
            Future<?> queued = scope.submit(() -> 42);
            expect(RejectedExecutionException.class, () -> scope.submit(() -> 43));
            queued.cancel(false);
            Future<?> replacement = scope.submit(() -> 44);
            scope.close();
            assert replacement.isCancelled();
            assert running.isDone();
            expect(RejectedExecutionException.class, () -> scope.submit(() -> null));
        } finally {scope.close();}
        YHttpClient client = new YHttpClient(Arrays.asList("api.example.org"),1000,1000,1024);
        assert client.validateEndpoint("https://api.example.org/v1").getHost().equals("api.example.org");
        for(String address:Arrays.asList("http://api.example.org","https://api.example.org.evil.org","https://api.example.org@evil.org","https://api.example.org:8443","https://api.example.org/#x"))
            expect(IllegalArgumentException.class,() -> client.validateEndpoint(address));
        expect(IllegalArgumentException.class, () -> client.execute("https://api.example.org","GET",Collections.singletonMap("Authorization","x\r\ny"),null));
        expect(IllegalArgumentException.class, () -> client.execute("https://api.example.org","GET",Collections.emptyMap(),new byte[1]));
        byte[] bytes = {1};
        var response = new YHttpClient.Response(200,Collections.emptyMap(),bytes);
        bytes[0]=2; response.body()[0]=3;
        assert response.body()[0]==1 && response.successful();
        System.out.println("Full SDK boundary, hook ownership, worker scope and HTTPS policy checks passed");
    }
}
