package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.controller.ApiExceptionHandler;
import com.learnobots.backend.config.WebConfig;
import com.learnobots.backend.controller.AdminCourseController;
import com.learnobots.backend.controller.AdminMaterialController;
import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.service.MaterialService;
import org.springframework.mock.web.MockMultipartFile;
import com.learnobots.backend.controller.CourseController;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.AdminKeyInterceptor;
import com.learnobots.backend.service.CourseAdminService;
import com.learnobots.backend.service.MaterialFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(CourseAuthorizationTest.MvcConfig.class)
@TestPropertySource(properties = "admin.api.key=synthetic-test-only")
class CourseAuthorizationTest {
    @TestConfiguration
    @EnableWebMvc
    @Import({FrontendOrigins.class, ApiExceptionHandler.class, WebConfig.class, AdminKeyInterceptor.class,
            CourseController.class, AdminCourseController.class, AdminMaterialController.class, CourseAdminService.class,
            com.learnobots.backend.controller.RagAdminController.class})
    static class MvcConfig {}

    private static final String ADMIN = "/api/admin/courses";
    private static final String HEADER = "X-Admin-Key";
    private static final String KEY = "synthetic-test-only";
    private static final String INPUT = """
            {"title":" New ","description":"Updated"}
            """;

    @MockitoBean MaterialService materialService;
    @MockitoBean com.learnobots.backend.service.HybridCourseRetriever retriever;
    @MockitoBean MaterialFiles files;
    @MockitoBean CourseRepository courses;
    @MockitoBean MaterialRepository materials;
    @MockitoBean MaterialChunkRepository chunks;
    @MockitoBean ProgressRepository progress;
    @MockitoBean ChatSessionRepository sessions;
    @MockitoBean ChatMessageRepository messages;
    @MockitoBean MessageSourceRepository sources;

    private MockMvc mvc;
    private final Course stored = new Course("Original", "Initial");

    @BeforeEach
    void setUp(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        when(courses.findAll()).thenReturn(List.of(stored));
        when(courses.findById(1L)).thenReturn(Optional.of(stored));
        when(courses.findForDeletionById(1L)).thenReturn(Optional.of(stored));
        when(courses.save(any(Course.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void retrievalPreviewRequiresTheAdminKeyAndDoesNotEchoIt() throws Exception {
        when(courses.existsById(1L)).thenReturn(true);
        String url = "/api/admin/rag/search?courseId=1&q=loops";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header(HEADER, "synthetic-wrong")).andExpect(status().isUnauthorized())
                .andExpect(content().string("{\"error\":\"Admin key is missing or wrong.\"}"));
        verifyNoInteractions(retriever);
        mvc.perform(get(url).header(HEADER, KEY)).andExpect(status().isOk())
                .andExpect(header().doesNotExist(HEADER)).andExpect(content().json("[]"));
        verify(retriever).retrieveDetailed(1L, "loops");
    }

    @Test
    void publicList() throws Exception {
        mvc.perform(get("/api/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Original"));
    }

    @Test
    void publicPostRemoved() throws Exception {
        mvc.perform(post("/api/courses").contentType("application/json").content(INPUT))
                .andExpect(status().isMethodNotAllowed());
        assertUntouched();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "incorrect")
    void rejectAdminRequests(String key) throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(
                post(ADMIN).contentType("application/json").content(INPUT),
                put(ADMIN + "/1").contentType("application/json").content(INPUT),
                delete(ADMIN + "/1"), get(ADMIN), get(ADMIN + "/1"))) {
            if (key != null) {
                request.header(HEADER, key);
            }
            mvc.perform(request).andExpect(status().isUnauthorized());
            assertUntouched();
        }
    }

    private void assertUntouched() {
        verifyNoInteractions(files, courses, materials, chunks, progress, sessions, messages, sources);
        assertEquals("Original", stored.getTitle());
        assertEquals("Initial", stored.getDescription());
    }

    @Test
    void trustedAdminPreflightAllowsTheKeyHeaderButTheActualRequestStillRequiresIt() throws Exception {
        String origin = "http://localhost:5173";
        mvc.perform(options(ADMIN + "/1").header("Origin", origin)
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "X-Admin-Key, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(put(ADMIN + "/1").header("Origin", origin).contentType("application/json").content(INPUT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Admin key is missing or wrong."));
        mvc.perform(get(ADMIN).header(HEADER, KEY).header("Origin", "https://example.invalid"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        assertUntouched();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "invalid")
    void everyMaterialRouteRequiresAnAdminKey(String key) throws Exception {
        String collection = ADMIN + "/1/materials";
        String item = "/api/admin/materials/7";
        for (var request : List.of(
                multipart(collection).file("file", new byte[]{65}), get(collection), get(item),
                put(item).contentType("application/json").content(INPUT), delete(item))) {
            if (key != null) request.header(HEADER, key);
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(materialService);
    }

    @Test
    void oversizedUploadUsesTheSrsBadRequestContract() throws Exception {
        var upload = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{65});
        when(materialService.upload(1L, null, upload))
                .thenThrow(new org.springframework.web.multipart.MaxUploadSizeExceededException(10_485_760));
        mvc.perform(multipart(ADMIN + "/1/materials").file(upload).header(HEADER, KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("The file is too large (maximum 10 MB)."));
    }

    @Test
    void adminCanUploadListViewRenameAndDeleteMaterialMetadata() throws Exception {
        String collection = ADMIN + "/1/materials";
        String item = "/api/admin/materials/7";
        var upload = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{65});
        var view = new MaterialView(7L, 1L, "a.txt", "txt", 1L, 1, null, true);
        when(materialService.upload(1L, null, upload)).thenReturn(view);
        when(materialService.get(7L)).thenReturn(view);
        when(materialService.list(1L)).thenReturn(List.of(view));
        when(materialService.rename(7L, "New")).thenReturn(new MaterialView(7L, 1L, "New", "txt", 1L, 1, null, true));
        mvc.perform(multipart(collection).file(upload).header(HEADER, KEY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.indexingFailed").value(true));
        mvc.perform(get(collection).header(HEADER, KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("a.txt"));
        mvc.perform(get(item).header(HEADER, KEY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fileType").value("txt")).andExpect(jsonPath("$.fileReference").doesNotExist());
        mvc.perform(put(item).header(HEADER, KEY).contentType("application/json").content("{\"title\":\"New\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("New"));
        mvc.perform(delete(item).header(HEADER, KEY)).andExpect(status().isNoContent());
        verify(materialService).delete(7L);
    }

    @Test
    void adminReads() throws Exception {
        mvc.perform(get(ADMIN).header(HEADER, KEY)).andExpect(status().isOk());
        mvc.perform(get(ADMIN + "/1").header(HEADER, KEY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Original"));
    }

    @Test
    void adminCreate() throws Exception {
        mvc.perform(post(ADMIN).header(HEADER, KEY).contentType("application/json").content(INPUT))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.title").value("New"));
        verify(courses).save(any(Course.class));
    }

    @Test
    void blankTitle() throws Exception {
        mvc.perform(post(ADMIN).header(HEADER, KEY).contentType("application/json")
                        .content("{\"title\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Title must not be empty."));
        assertUntouched();
    }

    @Test
    void adminUpdate() throws Exception {
        mvc.perform(put(ADMIN + "/1").header(HEADER, KEY).contentType("application/json").content(INPUT))
                .andExpect(status().isOk());
        verify(courses).save(same(stored));
        assertEquals("New", stored.getTitle());
        assertEquals("Updated", stored.getDescription());
    }

    @Test
    void adminDelete() throws Exception {
        mvc.perform(delete(ADMIN + "/1").header(HEADER, KEY)).andExpect(status().isNoContent());
        verify(courses).deleteById(1L);
    }
}
