package com.nathanielhu.fswd;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FswdApplication {

    public static void main(String[] args) {
        SpringApplication.run(FswdApplication.class, args);
    }
}
