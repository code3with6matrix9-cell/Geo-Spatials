package com.remosens.geospatials.config.v2;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables the scheduled outbox poller outside tests explicitly configured to
 * disable scheduling. The worker bean itself remains available for direct
 * invocation in tests and operational tooling.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "app.email.v2.outbox.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class VerificationOutboxSchedulingConfig {
}
