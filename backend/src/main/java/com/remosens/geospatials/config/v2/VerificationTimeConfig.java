package com.remosens.geospatials.config.v2;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class VerificationTimeConfig {

    @Bean("verificationClock")
    public Clock verificationClock() {
        return Clock.systemUTC();
    }
}
