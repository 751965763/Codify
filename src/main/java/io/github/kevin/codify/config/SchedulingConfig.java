package io.github.kevin.codify.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启 Spring 调度（Sprint 3：自动快照 FR-04-01、归档重试 NFR-03）。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
