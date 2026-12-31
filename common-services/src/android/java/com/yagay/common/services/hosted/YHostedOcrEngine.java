package com.yagay.common.services.hosted;

/** Host-provided local OCR engine contract. Implementations run in the host process. */
public interface YHostedOcrEngine {
    boolean available();
    String name();
    String recognize(byte[] imageBytes) throws Exception;
}
