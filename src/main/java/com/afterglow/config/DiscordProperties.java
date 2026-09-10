package com.afterglow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "discord")
public record DiscordProperties(String webhookUrl) {

    public boolean isConfigured() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }
}
