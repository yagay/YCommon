package com.yagay.common.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class YAppFacadesTest {
    @Test public void shizukuFacadeFailsClosedWithoutFramework() {
        YShizukuShell shell = new YShizukuShell(YAppFacadesTest.class.getClassLoader());
        assertFalse(shell.available());
        var result = shell.execute("id");
        assertFalse(result.ok());
        assertEquals(-1, result.exitCode());
        assertFalse(result.timedOut());
    }

    @Test public void shizukuFacadeRejectsInvalidCommands() {
        YShizukuShell shell = new YShizukuShell(YAppFacadesTest.class.getClassLoader());
        assertThrows(IllegalArgumentException.class, () -> shell.execute("   "));
        assertThrows(IllegalArgumentException.class, () -> shell.execute(null));
    }
}
