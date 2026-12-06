package com.quizverse.chassis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

/**
 * Externalized configuration (Microservices Patterns 11.2): adds shared defaults with the LOWEST precedence,
 * so each service's application.yml and environment variables can override anything.
 */
public class ChassisDefaultsPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                    .load("quiz-chassis-defaults", new ClassPathResource("quiz-chassis-defaults.yml"));
            sources.forEach(env.getPropertySources()::addLast);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load chassis defaults", e);
        }
    }
}
