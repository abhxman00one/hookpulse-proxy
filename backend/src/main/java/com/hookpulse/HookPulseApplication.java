package com.hookpulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class HookPulseApplication {

    public static void main(String[] args) {
        SpringApplication.run(HookPulseApplication.class, args);
    }
}
