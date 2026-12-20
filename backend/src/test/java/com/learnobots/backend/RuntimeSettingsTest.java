package com.learnobots.backend;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuntimeSettingsTest {
    @Test
    void productionPropertiesResolveOnlySyntheticInputsWithoutStartingBoot() throws IOException {
        var env = new MockEnvironment()
                .withProperty("DB_USERNAME", "demo-user").withProperty("DB_PASSWORD", "demo-pass")
                .withProperty("ADMIN_API_KEY", "demo-admin").withProperty("GROQ_API_KEY", "demo-provider")
                .withProperty("GROQ_MODEL", "demo-model");
        env.getPropertySources().addLast(new ResourcePropertySource(new ClassPathResource("application.properties")));
        assertEquals("demo-user", env.getProperty("spring.datasource.username"));
        assertEquals("demo-pass", env.getProperty("spring.datasource.password"));
        assertEquals("demo-admin", env.getProperty("admin.api.key"));
        assertEquals("demo-provider", env.getProperty("groq.api.key"));
        assertEquals("demo-model", env.getProperty("groq.model"));
        assertEquals("http://localhost:5173", env.getProperty("app.frontend-origins"));
    }
}
