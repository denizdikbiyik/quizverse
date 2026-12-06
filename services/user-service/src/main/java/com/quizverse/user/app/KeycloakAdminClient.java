package com.quizverse.user.app;

import com.quizverse.chassis.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

/**
 * Talks to the Keycloak Admin REST API with the confidential "quizverse-backend" service account
 * (client-credentials grant). Wrapped in a Resilience4j circuit breaker (Microservices Patterns 3.2.3).
 */
@Component
public class KeycloakAdminClient {

    private final RestClient http;
    private final CircuitBreaker breaker;
    private final String realm;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant tokenExpiry = Instant.EPOCH;

    public KeycloakAdminClient(@Value("${keycloak.admin.base-url}") String baseUrl,
                               @Value("${keycloak.admin.realm}") String realm,
                               @Value("${keycloak.admin.client-id}") String clientId,
                               @Value("${keycloak.admin.client-secret}") String clientSecret,
                               CircuitBreakerFactory<?, ?> breakers) {
        this.http = RestClient.builder().baseUrl(baseUrl).build();
        this.breaker = breakers.create("keycloak");
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public void setEnabled(String userId, boolean enabled) {
        breaker.run(() -> {
            http.put().uri("/admin/realms/{realm}/users/{id}", realm, userId)
                    .header("Authorization", "Bearer " + accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("enabled", enabled))
                    .retrieve().toBodilessEntity();
            return null;
        }, ex -> {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "IDENTITY_UNAVAILABLE",
                    "Kimlik sunucusuna ulaşılamıyor, lütfen tekrar deneyin");
        });
    }

    @SuppressWarnings("unchecked")
    private synchronized String accessToken() {
        if (token != null && Instant.now().isBefore(tokenExpiry)) {
            return token;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<String, Object> res = http.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Map.class);
        token = (String) res.get("access_token");
        tokenExpiry = Instant.now().plusSeconds(((Number) res.get("expires_in")).longValue() - 30);
        return token;
    }
}
