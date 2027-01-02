package com.peavine.site;

import com.peavine.site.administration.Bootstrap;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({SiteSettings.class, PickupSettings.class})
public class PeavineApplication {
    public static void main(String[] args) throws java.io.IOException {
        if (java.util.Arrays.asList(args).contains("--init-owner")) {
            var app=new SpringApplication(PeavineApplication.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            try (var context=app.run(args)) {
                Bootstrap.prompt(context.getBean(Bootstrap.class));
            }
            return;
        }
        SpringApplication.run(PeavineApplication.class, args);
    }
}
