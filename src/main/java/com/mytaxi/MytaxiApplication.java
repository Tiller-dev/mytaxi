package com.mytaxi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MytaxiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MytaxiApplication.class, args);
    }
}
