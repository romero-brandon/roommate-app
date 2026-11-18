package com.roommate.backend.household.chore;

import com.roommate.backend.household.chore.ChoreNotifications.Result;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@ConditionalOnProperty(name = "app.chores.email.endpoint")
class ChoreEmailDispatcher {
    private final ChoreNotifications notifications;
    private final Clock clock;
    private final String endpoint;
    private final String token;
    private final RestClient client;

    @Autowired
    ChoreEmailDispatcher(ChoreNotifications notifications, Clock clock,
                         @Value("${app.chores.email.endpoint}") String endpoint,
                         @Value("${app.chores.email.token:}") String token) {
        this(notifications, clock, endpoint, token, createClient());
    }

    ChoreEmailDispatcher(ChoreNotifications notifications, Clock clock, String endpoint, String token, RestClient client) {
        this.notifications = notifications;
        this.clock = clock;
        this.endpoint = endpoint;
        this.token = token;
        this.client = client;
    }

    private static RestClient createClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory).build();
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 5000)
    void dispatch() {
        for (int attempt = 0; attempt < 10; attempt++) {
            if (!deliverNext()) return;
        }
    }

    private boolean deliverNext() {
        var lease = notifications.claim(clock.instant()).orElse(null);
        if (lease == null) return false;
        var message = notifications.eligibleEmail(lease, clock.instant()).orElse(null);
        if (message == null) {
            notifications.finish(lease, clock.instant(), Result.SUPPRESSED);
            return true;
        }
        Result result;
        try {
            var response = client.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        headers.set("Idempotency-Key", lease.id().toString());
                        if (!token.isBlank()) headers.setBearerAuth(token);
                    })
                    .body(message).retrieve().toBodilessEntity();
            result = response.getStatusCode().is2xxSuccessful() ? Result.DELIVERED : Result.FAILED;
        } catch (RestClientResponseException exception) {
            int code = exception.getStatusCode().value();
            result = code >= 500 || code == 408 || code == 429 ? Result.RETRY : Result.FAILED;
        } catch (RestClientException exception) {
            result = Result.RETRY;
        }
        notifications.finish(lease, clock.instant(), result);
        return true;
    }
}
