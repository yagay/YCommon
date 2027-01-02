package com.yagay.common.security;

import org.junit.Test;
import static org.junit.Assert.*;

public class YBiometricGateTest {
    @Test
    public void promptOptionsValidateAndNormalize() {
        YBiometricGate.PromptOptions options = new YBiometricGate.PromptOptions(
            "  Confirm payment  ", "Bank", null, " ", true);
        assertEquals("Confirm payment", options.title());
        assertEquals("Bank", options.subtitle());
        assertEquals("", options.description());
        assertEquals("Cancel", options.negativeText());
        assertTrue(options.allowDeviceCredential());

        YBiometricGate.PromptOptions standard = YBiometricGate.PromptOptions.standard("Unlock", "Vault");
        assertEquals("Unlock", standard.title());
        assertEquals("Vault", standard.subtitle());
        assertFalse(standard.allowDeviceCredential());
    }

    @Test
    public void promptOptionsRejectOversizedFields() {
        assertThrows(IllegalArgumentException.class, () -> new YBiometricGate.PromptOptions("", null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new YBiometricGate.PromptOptions(new String(new char[121]).replace('\0', 'x'), null, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new YBiometricGate.PromptOptions("Title", new String(new char[241]).replace('\0', 'x'), null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new YBiometricGate.PromptOptions("Title", null, new String(new char[241]).replace('\0', 'x'), null, false));
        assertThrows(IllegalArgumentException.class, () -> new YBiometricGate.PromptOptions("Title", null, null, new String(new char[41]).replace('\0', 'x'), false));
    }
}
