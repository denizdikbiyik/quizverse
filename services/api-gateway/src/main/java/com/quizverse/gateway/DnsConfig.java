package com.quizverse.gateway;

import java.time.Duration;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reactor Netty caches DNS answers for the TTL the DNS server returns (Docker's embedded DNS: 600 s).
 * When a service container is re-created it gets a new IP, and the gateway kept calling the old one
 * ("No route to host") until it was restarted. A short cache keeps routing correct after redeploys.
 * (On Kubernetes, Service ClusterIPs are stable, so this matters mostly for Docker Compose.)
 */
@Configuration
public class DnsConfig {

    @Bean
    HttpClientCustomizer shortDnsCache() {
        return client -> client.resolver(spec -> spec
                .cacheMaxTimeToLive(Duration.ofSeconds(10))
                .cacheNegativeTimeToLive(Duration.ofSeconds(2)));
    }
}
