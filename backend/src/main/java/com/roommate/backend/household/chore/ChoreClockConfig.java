package com.roommate.backend.household.chore;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@EnableScheduling
class ChoreClockConfig {
    // the services use this clock for now and apply the household zone for calendar dates
    @Bean
    Clock choreClock() {
        return Clock.systemUTC();
    }

    @Bean
    ThreadPoolTaskScheduler choreScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("chore-worker-");
        return scheduler;
    }
}
