package com.afterglow.scheduler;

import com.afterglow.config.DiscordProperties;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 배치 스케줄러 실패를 Discord webhook으로 알린다({@link ScheduledJobRunner}가 실패마다 호출).
 * discord.webhook-url이 비어있으면(DISCORD_WEBHOOK_URL 미설정) 조용히 아무것도 하지 않는다.
 * webhook 전송 자체가 실패해도 스케줄러 실행 결과에는 영향을 주지 않는다(로그만 남김).
 */
@Component
public class DiscordNotifier {

    private static final Logger log = LoggerFactory.getLogger(DiscordNotifier.class);
    private static final int MESSAGE_MAX_LENGTH = 1500;

    private final WebClient discordWebClient;
    private final DiscordProperties discordProperties;

    public DiscordNotifier(WebClient discordWebClient, DiscordProperties discordProperties) {
        this.discordWebClient = discordWebClient;
        this.discordProperties = discordProperties;
    }

    public void notifyFailure(String jobName, String errorMessage) {
        if (!discordProperties.isConfigured()) {
            return;
        }
        String content = ":x: **" + jobName + "** 스케줄러 실패\n```\n" + truncate(errorMessage) + "\n```";
        try {
            discordWebClient.post()
                    .uri(discordProperties.webhookUrl())
                    .bodyValue(Map.of("content", content))
                    .retrieve()
                    .toBodilessEntity()
                    .timeout(Duration.ofSeconds(5))
                    .block();
        } catch (Exception ex) {
            log.warn("Discord webhook 전송 실패 (job={})", jobName, ex);
        }
    }

    private String truncate(String message) {
        if (message == null || message.isBlank()) {
            return "(에러 메시지 없음)";
        }
        return message.length() > MESSAGE_MAX_LENGTH ? message.substring(0, MESSAGE_MAX_LENGTH) + "..." : message;
    }
}
