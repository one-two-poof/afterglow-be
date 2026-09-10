package com.afterglow.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class DiscordConfig {

    /** webhook URL 자체가 배포마다 다른 전체 URI라 baseUrl 없이 범용으로 둔다. */
    @Bean
    WebClient discordWebClient() {
        return WebClient.builder().build();
    }
}
