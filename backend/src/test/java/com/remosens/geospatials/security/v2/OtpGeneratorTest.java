package com.remosens.geospatials.security.v2;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OtpGeneratorTest {

    @Test
    void generatesSixDigitNumericCodesUsingRandomness() {
        OtpGenerator generator = new OtpGenerator();
        Set<String> generated = new HashSet<>();

        for (int i = 0; i < 100; i++) {
            String otp = generator.generate();
            assertTrue(otp.matches("\\d{6}"));
            assertEquals(6, otp.length());
            generated.add(otp);
        }

        assertTrue(generated.size() > 1);
    }
}
