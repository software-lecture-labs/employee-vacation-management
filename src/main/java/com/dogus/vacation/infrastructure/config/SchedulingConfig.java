package com.dogus.vacation.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Zamanlanmış görevleri açar ({@code app.scheduling.enabled}, varsayılan açık).
 *
 * <p>Test profilinde kapalıdır: testler gece görevini beklemez, mediator'a isteği kendileri
 * gönderir.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
