package com.sportbuddy.sportbuddy.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TimeConfiguration {

    @Bean
    Clock sportbuddyClock() {
        return Clock.system(ZoneId.of("Europe/Bucharest"));
    }
}
