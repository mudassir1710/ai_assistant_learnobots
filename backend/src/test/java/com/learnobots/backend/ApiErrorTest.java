package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.repository.ChatMessageRepository;
import com.learnobots.backend.service.AiRateLimitException;
import com.learnobots.backend.service.AiUnavailableException;
import com.learnobots.backend.service.GroqService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(OfflineChatServer.Config.class)
@TestPropertySource(properties = "app.frontend-origins=https://school.example, https://learn.example")
class ApiErrorTest {
    private static final String ORIGIN = "https://learn.example";
    @Autowired GroqService groq;
    @Autowired ChatMessageRepository messages;
    private MockMvc mvc;

    @BeforeEach
    void setup(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private MockHttpServletRequestBuilder chat(String message) {
        return post("/api/chat").secure(true).header("Origin", ORIGIN).contentType("application/json")
                .content("""
                        {"courseId":1,"message":"%s"}
                        """.formatted(message));
    }

    @Test
    void credentialedCorsAndPostValidationUseTheSameConfiguredOrigins() throws Exception {
        mvc.perform(chat("test")).andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/chat").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/courses").header("Origin", "https://school.example"))
                .andExpect(status().isOk()).andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "https://*.example", "https://school.example,*", "null", "http://school.example"})
    void unsafeOriginsAreRejected(String origin) {
        assertThrows(IllegalArgumentException.class, () -> new FrontendOrigins(origin));
    }

    @Test
    void validationAndBindingErrorsUseSafeMessages() throws Exception {
        mvc.perform(chat(" ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Message must not be empty."));
        mvc.perform(chat("Hi").content("{private")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid request. Please check your input."));
        mvc.perform(get("/api/chat/sessions").param("learnerId", "private"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid request. Please check your input."));
    }

    @Test
    void providerFailuresDoNotInstallCookiesOrDisablePublicReads() throws Exception {
        doThrow(new AiRateLimitException("private")).when(groq).generateAnswer(isNull(), anyList(), eq("busy"));
        doThrow(new AiUnavailableException("private")).when(groq).generateAnswer(isNull(), anyList(), eq("offline"));
        mvc.perform(chat("busy")).andExpect(status().isTooManyRequests())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.error").value("Too many requests. Please wait a moment and try again."));
        mvc.perform(chat("offline")).andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.error").value("The AI service is unavailable right now."));
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("success"));
        mvc.perform(get("/api/courses")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void persistenceFailureIsSanitizedAndDoesNotInstallACookie() throws Exception {
        doThrow(new DataIntegrityViolationException("private")).when(messages)
                .save(argThat(message -> "save".equals(message.getContent())));
        mvc.perform(chat("save")).andExpect(status().isInternalServerError())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.error").value("The server could not complete the request."));
    }
}
