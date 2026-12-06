package com.quizverse.chassis.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "quiz.security")
public class SecurityProperties {

    /** Internal JWKS URL of Keycloak (back-channel). */
    private String jwkSetUri;
    /** Expected "iss" claim (public URL of the realm). */
    private String issuer;
    /** Expected audience. */
    private String audience = "quizverse-api";
    /** Ant patterns that are reachable without a token (GET only unless prefixed with "ANY "). */
    private List<String> publicPaths = new ArrayList<>();

    public String getJwkSetUri() { return jwkSetUri; }
    public void setJwkSetUri(String jwkSetUri) { this.jwkSetUri = jwkSetUri; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public String getAudience() { return audience; }
    public void setAudience(String audience) { this.audience = audience; }
    public List<String> getPublicPaths() { return publicPaths; }
    public void setPublicPaths(List<String> publicPaths) { this.publicPaths = publicPaths; }
}
