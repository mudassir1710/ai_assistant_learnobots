package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.controller.ApiExceptionHandler;
import com.learnobots.backend.controller.ChatController;
import com.learnobots.backend.controller.CourseController;
import com.learnobots.backend.controller.CourseMaterialController;
import com.learnobots.backend.controller.HealthController;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Learner;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.service.*;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

// Explicitly selected with -Dtest=OfflineChatServer. No Boot auto-configuration or data source.
class OfflineChatServer {
    @Test
    @EnabledIfSystemProperty(named = "chat.offline.seconds", matches = "[1-9][0-9]{0,3}")
    void serve() throws Exception {
        runServer(false);
    }

    @Test
    void measureRejections() throws Exception {
        runServer(true);
    }

    private void runServer(boolean benchmark) throws Exception {
        var web = new AnnotationConfigWebApplicationContext();
        TestPropertyValues.of("chat.allow-loopback-http=true").applyTo(web);
        web.register(Config.class);
        Tomcat server = new Tomcat();
        Path base = Files.createTempDirectory(Path.of("target"), "offline-chat-").toAbsolutePath();
        server.setBaseDir(base.toString());
        server.setPort(benchmark ? 0 : 8080);
        server.getConnector().setProperty("address", "127.0.0.1");
        var context = server.addContext("", base.toString());
        Tomcat.addServlet(context, "mvc", new DispatcherServlet(web)).setLoadOnStartup(1);
        context.addServletMapping("/", "mvc");
        try {
            server.start();
            if (benchmark) {
                measure(server.getConnector().getLocalPort());
                verifyNoInteractions(web.getBean(GroqService.class));
                return;
            }
            System.out.println("Synthetic chat ready at http://localhost:8080");
            Thread.sleep(Integer.getInteger("chat.offline.seconds") * 1000L);
        } finally {
            server.stop();
            server.destroy();
        }
    }

    // One warm-up, then 7 rounds of 3 invalid inputs. Include HTTP and response body consumption.
    private void measure(int port) throws Exception {
        var uri = URI.create("http://localhost:" + port + "/api/chat");
        var inputs = List.of("{\"courseId\":1,\"message\":\" \"}", "{\"message\":\"Hi\"}",
                "{\"courseId\":1,\"message\":\"" + "x".repeat(2001) + "\"}");
        double[] times = new double[21];
        try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            for (int i = -1; i < times.length; i++) {
                var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                        .header("Origin", "http://localhost:5173").header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(inputs.get(Math.max(i, 0) % inputs.size()))).build();
                long start = System.nanoTime();
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                double elapsed = (System.nanoTime() - start) / 1_000_000.0;
                assertEquals(400, response.statusCode());
                if (i >= 0) times[i] = elapsed;
            }
        }
        System.out.println("NFR-1 samples ms " + Arrays.toString(times));
        Arrays.sort(times);
        long passed = Arrays.stream(times).filter(ms -> ms < 1000).count();
        System.out.printf("NFR-1 n=%d median=%.3f min=%.3f max=%.3f ms within=%.2f%%%n",
                times.length, times[times.length / 2], times[0], times[times.length - 1], 100.0 * passed / times.length);
        assertEquals(times.length, passed);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableTransactionManagement
    @Import({FrontendOrigins.class, ApiExceptionHandler.class, ChatController.class, ChatOwnership.class,
            ChatService.class, ChatTurnPersistence.class, HealthController.class, CourseController.class,
            CourseMaterialController.class})
    static class Config {
        // Exercises Spring transaction interception only. MySQL rollback is tested separately.
        @Bean PlatformTransactionManager transactionManager() {
            var manager = mock(PlatformTransactionManager.class);
            when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
            return manager;
        }

        @Bean CourseRepository courses() {
            var courses = mock(CourseRepository.class);
            var course = new Course("Offline course", "Synthetic data only");
            ReflectionTestUtils.setField(course, "id", 1L);
            when(courses.findAll()).thenReturn(List.of(course));
            when(courses.existsById(1L)).thenReturn(true);
            when(courses.findForShareById(1L)).thenReturn(Optional.of(course));
            return courses;
        }

        @Bean LearnerRepository learners() {
            var learners = mock(LearnerRepository.class);
            for (long id : List.of(9L, 10L)) {
                when(learners.existsById(id)).thenReturn(true);
                when(learners.findForShareById(id)).thenReturn(Optional.of(new Learner()));
            }
            return learners;
        }

        @Bean ChatSessionRepository sessions() {
            var sessions = mock(ChatSessionRepository.class);
            var rows = new ConcurrentSkipListMap<Long, ChatSession>();
            var ids = new AtomicLong();
            when(sessions.save(any())).thenAnswer(call -> {
                ChatSession row = call.getArgument(0);
                ReflectionTestUtils.setField(row, "id", ids.incrementAndGet());
                ReflectionTestUtils.setField(row, "createdAt", LocalDateTime.now());
                rows.put(row.getId(), row);
                return row;
            });
            when(sessions.findById(anyLong())).thenAnswer(call ->
                    Optional.ofNullable(rows.get(call.getArgument(0, Long.class))));
            when(sessions.findForUpdateById(anyLong())).thenAnswer(call ->
                    Optional.ofNullable(rows.get(call.getArgument(0, Long.class))));
            when(sessions.findActiveOwnerExpiry(any(), any())).thenAnswer(call ->
                    rows.values().stream().filter(s -> active(s, call.getArgument(0), call.getArgument(1)))
                            .map(ChatSession::getOwnerExpiresAt).min(Instant::compareTo));
            when(sessions.findByLearnerIdAndOwnerTokenHashAndOwnerExpiresAtAfterOrderByIdDesc(
                    anyLong(), any(), any())).thenAnswer(call ->
                    rows.descendingMap().values().stream()
                            .filter(s -> call.getArgument(0).equals(s.getLearnerId()))
                            .filter(s -> active(s, call.getArgument(1), call.getArgument(2))).toList());
            return sessions;
        }

        private boolean active(ChatSession s, byte[] hash, Instant now) {
            return Arrays.equals(s.getOwnerTokenHash(), hash) && s.getOwnerExpiresAt().isAfter(now);
        }

        @Bean ChatMessageRepository messages() {
            var messages = mock(ChatMessageRepository.class);
            var rows = new ConcurrentSkipListMap<Long, ChatMessage>();
            var ids = new AtomicLong();
            when(messages.save(any())).thenAnswer(call -> {
                ChatMessage row = call.getArgument(0);
                ReflectionTestUtils.setField(row, "id", ids.incrementAndGet());
                ReflectionTestUtils.setField(row, "createdAt", LocalDateTime.now());
                rows.put(row.getId(), row);
                return row;
            });
            when(messages.findTop6BySessionIdOrderByIdDesc(anyLong())).thenAnswer(call ->
                    rows.descendingMap().values().stream()
                            .filter(m -> m.getSessionId().equals(call.getArgument(0))).limit(6).toList());
            when(messages.findBySessionIdOrderByIdAsc(anyLong())).thenAnswer(call ->
                    rows.values().stream().filter(m -> m.getSessionId().equals(call.getArgument(0))).toList());
            return messages;
        }

        @Bean GroqService groq() {
            var groq = mock(GroqService.class);
            when(groq.generateAnswer(nullable(String.class), anyList(), anyString())).thenAnswer(call ->
                    "Offline answer. Prior messages: " + call.getArgument(1, List.class).size());
            return groq;
        }

        @Bean CourseRetriever retriever() { return mock(CourseRetriever.class); }
        @Bean MaterialRepository materialRepository() { return mock(MaterialRepository.class); }
        @Bean MaterialService materials() { return mock(MaterialService.class); }
        @Bean MessageSourceRepository sources() { return mock(MessageSourceRepository.class); }
    }
}
