package com.pki.ca.config;

import java.time.Clock;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class LifecycleConfig {
    @Bean(name="operationsScheduler")
    org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler operationsScheduler() {
        var pool=new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        pool.setThreadNamePrefix("pki-monitor-");
        return pool;
    }
    @Bean(name="taskScheduler")
    org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler taskScheduler() {
        var pool=new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        pool.setThreadNamePrefix("pki-job-");
        return pool;
    }
    @Bean
    Clock lifecycleClock() { return Clock.systemUTC(); }
}
