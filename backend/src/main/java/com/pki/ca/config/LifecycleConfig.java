package com.pki.ca.config;

import java.time.Clock;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class LifecycleConfig {
    @Bean
    Clock lifecycleClock() { return Clock.systemUTC(); }
}
