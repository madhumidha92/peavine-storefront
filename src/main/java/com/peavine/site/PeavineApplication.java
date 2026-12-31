package com.peavine.site;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({SiteSettings.class, PickupSettings.class})
public class PeavineApplication {
    public static void main(String[] args) {
        SpringApplication.run(PeavineApplication.class, args);
    }
}
