package com.whrm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** WHRM application entry point. */
@SpringBootApplication
@EnableScheduling
public class WhrApp {

    /** Main entry point. */
    public static void main(String[] args) {
        SpringApplication.run(WhrApp.class, args);
    }
}
