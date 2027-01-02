package com.yagay.common.sdk.privilege;

import com.yagay.hook.CommonRootCommand;
import java.util.concurrent.atomic.AtomicInteger;

public final class YRootShellTest {
    static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) {
        check(CommonRootCommand.isSafeSuBinary("su"));
        check(CommonRootCommand.isSafeSuBinary("/system/bin/su"));
        check(!CommonRootCommand.isSafeSuBinary("/system/bin/sh"));
        check(!CommonRootCommand.isSafeSuBinary("/system/../su"));
        check(!CommonRootCommand.isSafeSuBinary("su;id"));
        try {
            CommonRootCommand.run("../su", "id", 5, 64, false);
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
        }
        try {
            new YRootShell("/system/bin/sh");
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
        }
        AtomicInteger calls = new AtomicInteger();
        YRootShell shell = new YRootShell("su", (binary, command, timeout, limit, tail) -> {
            calls.incrementAndGet();
            check(binary.equals("su"));
            if (command.equals("id -u")) {
                return new CommonRootCommand.Result(CommonRootCommand.Status.SUCCESS, 0, "0\n", false);
            }
            if (command.equals("exit7")) {
                return new CommonRootCommand.Result(CommonRootCommand.Status.EXIT_ERROR, 7, "out", false);
            }
            return new CommonRootCommand.Result(CommonRootCommand.Status.SUCCESS, 0, "ok", true);
        });
        check(shell.available());
        var result = shell.execute("echo ok", 5, 128, true);
        check(result.ok() && result.output().equals("ok") && result.truncated());
        var exit = shell.execute("exit7");
        check(exit.status() == YRootShell.Status.EXIT_ERROR && exit.exitCode() == 7);
        check(shell.execute("").status() == YRootShell.Status.INVALID);
        check(shell.execute("id", 0, 64, false).status() == YRootShell.Status.INVALID);
        check(shell.execute("id", 5, 0, false).status() == YRootShell.Status.INVALID);
        int before = calls.get();
        shell.close();
        check(shell.execute("id -u").status() == YRootShell.Status.CLOSED);
        check(calls.get() == before);
        System.out.println("YRootShellTest passed");
    }
}
