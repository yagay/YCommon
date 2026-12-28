package com.yagay.common.sdk.config;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;

public final class YHostedConfigGenerationTest {
    public static void main(String[] args) throws Exception {
        var file=Files.createTempDirectory("hosted-schema-test").resolve("settings.bin").toFile();
        var old=new YConfigStore(file,Map.of("enabled",false),true);
        assert old.patch(0,Map.of("enabled",true))==YConfigStore.Result.COMMITTED;
        old.retireWriter();
        try {
            old.patch(1,Map.of("enabled",false));
            throw new AssertionError("Retired generation could write");
        } catch (IOException expected) {}
        var upgrade=new YConfigStore(file,Map.of("enabled",false,"bookmarks","[]"),true);
        assert upgrade.snapshot().values().flag("enabled",false);
        assert upgrade.patch(1,Map.of("bookmarks","saved"))==YConfigStore.Result.COMMITTED;
        upgrade.retireWriter();
        var rollback=new YConfigStore(file,Map.of("enabled",false),true);
        assert rollback.patch(2,Map.of("enabled",false))==YConfigStore.Result.COMMITTED;
        rollback.retireWriter();
        var reinstall=new YConfigStore(file,Map.of("enabled",true,"bookmarks","[]"),true);
        assert reinstall.snapshot().values().text("bookmarks","").equals("saved");
        assert !reinstall.snapshot().values().flag("enabled",true);
        System.out.println("PASS hosted schema upgrade, retirement and rollback");
    }
}
