package com.learnobots.backend;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Opt in before Boot can start a DataSource. Never fall back to the application database.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = SprintMysqlTest.URL)
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_USERNAME", matches = SprintMysqlTest.USER)
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=" + SprintMysqlTest.URL,
        "spring.datasource.username=" + SprintMysqlTest.USER,
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=update",
        "spring.jpa.show-sql=false"
})
@interface SprintMysqlTest {
    String URL = "jdbc:mysql://localhost:3306/learnobotsprinttest";
    String USER = "learnobots_sprint";
}
