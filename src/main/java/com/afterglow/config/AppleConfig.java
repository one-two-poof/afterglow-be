package com.afterglow.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class AppleConfig {

    @Bean
    WebClient appleWebClient() {
        return WebClient.builder()
                .baseUrl("https://appleid.apple.com")
                .build();
    }
}
