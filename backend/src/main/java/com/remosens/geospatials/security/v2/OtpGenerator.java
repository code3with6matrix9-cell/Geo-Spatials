package com.remosens.geospatials.security.v2;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Locale;

@Component
public class OtpGenerator {

    private static final int OTP_BOUND = 1_000_000;

    private final SecureRandom secureRandom = new SecureRandom();

    public String generate() {
        return String.format(
                Locale.ROOT,
                "%06d",
                secureRandom.nextInt(OTP_BOUND)
        );
    }
}
