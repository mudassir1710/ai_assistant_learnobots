package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.config.WebConfig;
import com.learnobots.backend.controller.AdminLearnerController;
import com.learnobots.backend.controller.ApiExceptionHandler;
import com.learnobots.backend.controller.LearnerController;
import com.learnobots.backend.controller.ProgressController;
import com.learnobots.backend.controller.DashboardController;
import com.learnobots.backend.service.RecommendationService;
import com.learnobots.backend.dto.StudyRow;
import com.learnobots.backend.service.ProgressService;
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
            AdminLearnerController.class, LearnerController.class, LearnerService.class,
            ProgressController.class, ProgressService.class, DashboardController.class, RecommendationService.class})
    static class MvcConfig {}

    private static final String API = "/api/admin/learners";
    private static final String ITEM = API + "/7";
    private static final String KEY = "X-Admin-Key";
    private static final String INPUT = """
            {"name":"  Demo Two  ","email":" Demo+2@Example.TEST "}
            """;
    @MockitoBean CourseRepository courses;
    @MockitoBean MaterialRepository materials;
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
    void learnerDashboardAndRecommendationsExposeOnlyPublicStudyData() throws Exception {
        when(learners.existsById(7L)).thenReturn(true);
        when(courses.findStudyRows(7L)).thenReturn(List.of(new StudyRow(2L, "Intro", 5L, "Notes", null)));
        String origin = "http://localhost:5173";
        String base = "/api/learners/7/";
        mvc.perform(get(base + "dashboard").header("Origin", origin))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.learnerId").value(7))
                .andExpect(jsonPath("$.overall.notStarted").value(1))
                .andExpect(jsonPath("$.courses[0].courseTitle").value("Intro"))
                .andExpect(jsonPath("$.recommendations[0].materialId").value(5));
        mvc.perform(get(base + "recommendations").header("Origin", origin))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(content().json("""
                        [{"materialId":5,"materialTitle":"Notes","courseId":2,"courseTitle":"Intro"}]
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        for (var route : List.of("dashboard", "recommendations")) {
            mvc.perform(get("/api/learners/99/" + route)).andExpect(status().isNotFound());
            mvc.perform(get(base + route).header("Origin", "https://untrusted.invalid"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(base + route)).andExpect(status().isMethodNotAllowed());
        }
        verify(learners, never()).findById(any());
        verifyNoInteractions(sessions, progress, messages, sources);
    }

    private static final String TRACK = "/api/learners/7/courses/2/progress";

    private Material material(Long id) {
        var document = new Material();
        document.setCourseId(2L);
        ReflectionTestUtils.setField(document, "id", id);
        return document;
    }

    private Progress saved(Long courseId) {
        var row = new Progress();
        row.setLearnerId(7L);
        row.setCourseId(courseId);
        row.setMaterialId(11L);
        row.setStatus("COMPLETED");
        ReflectionTestUtils.setField(row, "updatedAt", LocalDateTime.of(2026, 1, 1, 12, 0));
        return row;
    }

    @Test
    void listsOnlyCurrentMaterialsWithScopedProgressAndDefaults() throws Exception {
        when(learners.existsById(7L)).thenReturn(true);
        when(courses.existsById(2L)).thenReturn(true);
        when(materials.findByCourseId(2L)).thenReturn(List.of(material(11L), material(12L)));
        when(progress.findByLearnerIdAndCourseId(7L, 2L)).thenReturn(List.of(saved(2L)));
        mvc.perform(get(TRACK).header("Origin", "http://localhost:5173")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].learnerId").value(7))
                .andExpect(jsonPath("$[0].courseId").value(2))
                .andExpect(jsonPath("$[0].materialId").value(11))
                .andExpect(jsonPath("$[0].updatedAt").exists())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[1].materialId").value(12))
                .andExpect(jsonPath("$[1].updatedAt").isEmpty())
                .andExpect(jsonPath("$[1].status").value("NOT_STARTED"));
        mvc.perform(get("/api/learners/8/courses/2/progress")).andExpect(status().isNotFound());
        mvc.perform(get("/api/learners/7/courses/3/progress")).andExpect(status().isNotFound());
        verify(progress).findByLearnerIdAndCourseId(7L, 2L);
        verifyNoMoreInteractions(progress);
    }

    private void allowProgress() {
        when(courses.findForShareById(2L)).thenReturn(Optional.of(new Course()));
        when(materials.findForProgressById(11L)).thenReturn(Optional.of(material(11L)));
    }

    @Test
    void canonicalProgressRoutesShareValidationAndRespectEachMaterialsCourse() throws Exception {
        String path = "/api/learners/7/progress";
        String origin = "http://localhost:5173";
        when(learners.existsById(7L)).thenReturn(true);
        var other = material(12L);
        other.setCourseId(3L);
        when(materials.findAll()).thenReturn(List.of(material(11L), other));
        when(progress.findByLearnerId(7L)).thenReturn(List.of(saved(2L)));
        mvc.perform(get(path).header("Origin", origin)).andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[1].courseId").value(3))
                .andExpect(jsonPath("$[1].status").value("NOT_STARTED"));
        mvc.perform(get("/api/learners/99/progress")).andExpect(status().isNotFound());
        mvc.perform(get(path).header("Origin", "https://untrusted.invalid")).andExpect(status().isForbidden());
        allowProgress();
        when(materials.findById(11L)).thenReturn(Optional.of(material(11L)));
        when(progress.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        String body = "{\"status\":\"IN_PROGRESS\"}";
        mvc.perform(put(path + "/11").header("Origin", origin).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.courseId").value(2))
                .andExpect(jsonPath("$.learnerId").value(7)).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(put(path + "/99").contentType("application/json").content(body))
                .andExpect(status().isNotFound());
        verify(materials).findForProgressById(11L);
        verify(progress).saveAndFlush(any());
    }

    @Test
    void createsOnceAndUpdatesTheSameRecordThroughEveryState() throws Exception {
        allowProgress();
        when(progress.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var capture = org.mockito.ArgumentCaptor.forClass(Progress.class);
        mvc.perform(put(TRACK + "/11").contentType("application/json").content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.learnerId").value(7)).andExpect(jsonPath("$.courseId").value(2))
                .andExpect(jsonPath("$.materialId").value(11));
        verify(progress).saveAndFlush(capture.capture());
        var original = capture.getValue();
        when(progress.findByLearnerIdAndMaterialId(7L, 11L)).thenReturn(Optional.of(original));
        for (String state : List.of("COMPLETED", "NOT_STARTED")) {
            mvc.perform(put(TRACK + "/11").contentType("application/json").content("{\"status\":\"" + state + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(state));
            assertEquals(state, original.getStatus());
        }
        verify(progress, times(3)).saveAndFlush(same(original));
        verify(learners, times(3)).findForUpdateById(7L);
        verify(materials, times(3)).findForProgressById(11L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":null}", "{\"status\":\"done\"}", "{\"status\":\"in progress\"}",
            "{\"status\":1}", "{\"status\":\"\"}"})
    void rejectsUnknownStatusesBeforeAnyWrite(String body) throws Exception {
        mvc.perform(put(TRACK + "/11").contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(courses, learners, materials, progress);
    }

    @Test
    void rejectsMissingLearnerCourseMaterialAndCrossCourseUpdates() throws Exception {
        allowProgress();
        var foreign = material(13L);
        foreign.setCourseId(3L);
        when(materials.findForProgressById(13L)).thenReturn(Optional.of(foreign));
        for (var path : List.of("/api/learners/8/courses/2/progress/11", "/api/learners/7/courses/9/progress/11",
                TRACK + "/12", TRACK + "/13")) {
            mvc.perform(put(path).contentType("application/json").content("{\"status\":\"COMPLETED\"}"))
                    .andExpect(status().isNotFound());
        }
        verifyNoInteractions(progress);
        var inconsistent = saved(3L);
        when(progress.findByLearnerIdAndMaterialId(7L, 11L)).thenReturn(Optional.of(inconsistent));
        mvc.perform(put(TRACK + "/11").contentType("application/json").content("{\"status\":\"NOT_STARTED\"}"))
                .andExpect(status().isBadRequest());
        assertEquals("COMPLETED", inconsistent.getStatus());
        verify(progress, never()).saveAndFlush(any());
    }

    @Test
    void progressAllowsOnlyConfiguredOriginsWithoutChatCredentials() throws Exception {
        mvc.perform(options(TRACK + "/11").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "Content-Type"))
                .andExpect(status().isOk()).andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(put(TRACK + "/11").header("Origin", "https://untrusted.invalid")
                        .contentType("application/json").content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(progress);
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
