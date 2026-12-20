package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.config.WebConfig;
import com.learnobots.backend.controller.AdminLearnerController;
import com.learnobots.backend.controller.ApiExceptionHandler;
import com.learnobots.backend.controller.LearnerController;
import com.learnobots.backend.dto.LearnerOption;
import com.learnobots.backend.entity.*;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.AdminKeyInterceptor;
import com.learnobots.backend.service.LearnerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(LearnerApiTest.MvcConfig.class)
@TestPropertySource(properties = "admin.api.key=synthetic")
class LearnerApiTest {
    @TestConfiguration
    @EnableWebMvc
    @Import({FrontendOrigins.class, WebConfig.class, AdminKeyInterceptor.class, ApiExceptionHandler.class,
            AdminLearnerController.class, LearnerController.class, LearnerService.class})
    static class MvcConfig {}

    private static final String API = "/api/admin/learners";
    private static final String ITEM = API + "/7";
    private static final String KEY = "X-Admin-Key";
    private static final String INPUT = """
            {"name":"  Demo Two  ","email":" Demo+2@Example.TEST "}
            """;
    @MockitoBean LearnerRepository learners;
    @MockitoBean ProgressRepository progress;
    @MockitoBean ChatSessionRepository sessions;
    @MockitoBean ChatMessageRepository messages;
    @MockitoBean MessageSourceRepository sources;
    private MockMvc mvc;
    private final Learner demo = new Learner();

    @BeforeEach
    void setup(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        demo.setName("Demo");
        demo.setEmail("demo@example.test");
        ReflectionTestUtils.setField(demo, "id", 7L);
        ReflectionTestUtils.setField(demo, "createdAt", LocalDateTime.of(2026, 1, 1, 12, 0));
        when(learners.findById(7L)).thenReturn(Optional.of(demo));
        when(learners.findForUpdateById(7L)).thenReturn(Optional.of(demo));
        when(learners.findAll(Sort.by("name", "id"))).thenReturn(List.of(demo));
        when(learners.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "wrong")
    void allAdminRoutesRequireKey(String key) throws Exception {
        for (var request : List.of(get(API), get(ITEM), post(API).contentType("application/json").content(INPUT),
                put(ITEM).contentType("application/json").content(INPUT), delete(ITEM))) {
            if (key != null) request.header(KEY, key);
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(learners, progress, sessions, messages, sources);
    }

    @Test
    void selectorHasOnlyIdAndNameAndNoPublicCrud() throws Exception {
        when(learners.findAllByOrderByNameAscIdAsc()).thenReturn(List.of(new LearnerOption(7L, "Demo")));
        mvc.perform(get("/api/learners").header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                .andExpect(content().json("[{\"id\":7,\"name\":\"Demo\"}]", org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(post("/api/learners").contentType("application/json").content(INPUT))
                .andExpect(status().isMethodNotAllowed());
        for (var request : List.of(get("/api/learners/7"), put("/api/learners/7"), delete("/api/learners/7"))) {
            mvc.perform(request).andExpect(status().is4xxClientError());
        }
        verify(learners).findAllByOrderByNameAscIdAsc();
        verifyNoMoreInteractions(learners);
    }

    @Test
    void administratorCanCreateListInspectAndUpdate() throws Exception {
        mvc.perform(post(API).header(KEY, "synthetic").contentType("application/json").content(INPUT))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Demo Two"))
                .andExpect(jsonPath("$.email").value("demo+2@example.test"));
        mvc.perform(get(API).header(KEY, "synthetic")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$[0].email").value("demo@example.test"));
        mvc.perform(get(ITEM).header(KEY, "synthetic")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7)).andExpect(jsonPath("$.createdAt").exists());
        mvc.perform(put(ITEM).header(KEY, "synthetic").contentType("application/json").content(INPUT))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Demo Two"));
        assertEquals(LocalDateTime.of(2026, 1, 1, 12, 0), demo.getCreatedAt());
        verify(learners).findForUpdateById(7L);
        verify(learners, times(2)).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"name\":\" \" ,\"email\":\"x@example.test\"}", "{\"name\":\"A\"}",
            "{\"name\":\"A\",\"email\":\"a..b@example.test\"}", "{\"name\":\"A\",\"email\":\"demo@localhost\"}",
            "{\"name\":\"A\",\"email\":\"a@a-.test\"}", "{\"name\":\"A\",\"email\":\"invalid\"}"})
    void invalidDetailsDoNotWrite(String input) throws Exception {
        for (var request : List.of(post(API), put(ITEM))) {
            mvc.perform(request.header(KEY, "synthetic").contentType("application/json").content(input))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").isNotEmpty());
        }
        verify(learners, never()).saveAndFlush(any());
        assertEquals("Demo", demo.getName());
    }

    @Test
    void emailUniquenessAllowsSelfAndRejectsDuplicatesIncludingInsertRace() throws Exception {
        when(learners.findByEmailIgnoreCase("demo+2@example.test")).thenReturn(Optional.of(demo));
        mvc.perform(post(API).header(KEY, "synthetic").contentType("application/json").content(INPUT))
                .andExpect(status().isConflict());
        mvc.perform(put(ITEM).header(KEY, "synthetic").contentType("application/json").content(INPUT))
                .andExpect(status().isOk());
        when(learners.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        doThrow(new DataIntegrityViolationException("private", new SQLException("private", "23000", 1062)))
                .when(learners).saveAndFlush(any());
        mvc.perform(post(API).header(KEY, "synthetic").contentType("application/json").content(INPUT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("A learner with that email already exists."));
    }

    @Test
    void unknownLearnerIsNotFound() throws Exception {
        String unknown = API + "/404";
        for (var request : List.of(get(unknown), put(unknown).contentType("application/json").content(INPUT), delete(unknown))) {
            mvc.perform(request.header(KEY, "synthetic")).andExpect(status().isNotFound());
        }
        verifyNoInteractions(sessions, progress, messages, sources);
    }

    @Test
    void deletionOnlyFollowsThisLearnersSessionsAndProgress() throws Exception {
        var session = new ChatSession();
        ReflectionTestUtils.setField(session, "id", 11L);
        session.setLearnerId(7L);
        var message = new ChatMessage();
        ReflectionTestUtils.setField(message, "id", 12L);
        var references = List.of(new MessageSource());
        var rows = List.of(new Progress());
        when(sessions.findByLearnerId(7L)).thenReturn(List.of(session));
        when(messages.findBySessionIdOrderByIdAsc(11L)).thenReturn(List.of(message));
        when(sources.findByMessageId(12L)).thenReturn(references);
        when(progress.findByLearnerId(7L)).thenReturn(rows);
        mvc.perform(delete(ITEM).header(KEY, "synthetic")).andExpect(status().isNoContent());
        var order = inOrder(learners, sources, messages, sessions, progress);
        order.verify(learners).findForUpdateById(7L);
        order.verify(sources).deleteAll(references);
        order.verify(messages).deleteAll(List.of(message));
        order.verify(sessions).deleteAll(List.of(session));
        order.verify(progress).deleteAll(rows);
        order.verify(learners).delete(demo);
    }
}
