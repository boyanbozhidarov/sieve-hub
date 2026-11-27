package com.sievehub.classifier;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SieveHubClassifierApplication {

    public static void main(String[] args) {
        SpringApplication.run(SieveHubClassifierApplication.class, args);
    }
}
