package com.peavine.site;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebAssets implements WebMvcConfigurer {
    @Override public void configureContentNegotiation(ContentNegotiationConfigurer config) {
        config.mediaType("mjs", MediaType.parseMediaType("application/javascript"));
        config.mediaType("webp", MediaType.parseMediaType("image/webp"));
    }
}
