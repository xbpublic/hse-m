package com.olderadmin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OlderAdminApplication {
    public static void main(String[] args) {
        SpringApplication.run(OlderAdminApplication.class, args);
    }
}
