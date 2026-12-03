package com.swe307.project3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching   // Redis cache: MySQL ve HDFS sonuclari Redis'te tutulur
public class Project3Application {
    public static void main(String[] args) {
        SpringApplication.run(Project3Application.class, args);
    }
}
