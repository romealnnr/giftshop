package com.giftshop.backend.common;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns @Scheduled methods on. Off in tests (outbox.scheduling.enabled=false):
 * a background job running during the tests would make them unpredictable.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "outbox.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
