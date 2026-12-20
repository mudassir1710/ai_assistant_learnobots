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
import org.springframework.mock.web.MockCookie;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(OfflineChatServer.Config.class)
@TestPropertySource(properties = "app.frontend-origins=https://school.example, https://learn.example")
class ApiErrorTest {
    private static final String ORIGIN = "https://learn.example";
    @Autowired GroqService groq;
    @Autowired PlatformTransactionManager transactions;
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
    void rejectsInvalidChatFieldsBeforeCallingGroq() throws Exception {
        clearInvocations(groq);
        for (String json : new String[]{"{\"courseId\":1}", "{\"message\":\"Hi\"}",
                "{\"courseId\":1,\"message\":\"\"}"}) {
            mvc.perform(chat("unused").content(json)).andExpect(status().isBadRequest());
        }
        mvc.perform(chat("x".repeat(2001))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Message is too long (maximum 2000 characters)."));
        mvc.perform(chat("Hi").content("{\"courseId\":999,\"message\":\"Hi\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Course not found."));
        verifyNoInteractions(groq);
        mvc.perform(chat("x".repeat(2000) + " ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").isNumber()).andExpect(jsonPath("$.answer").isString())
                .andExpect(jsonPath("$.grounded").value(false)).andExpect(jsonPath("$.sources").isEmpty());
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
        mvc.perform(get("/api/courses")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].title").value("Offline course"))
                .andExpect(jsonPath("$[0].description").value("Synthetic data only"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void springRequestsRollbackForNewAndExistingTurnsAfterGeneration(boolean existing) throws Exception {
        String question = existing ? "continuation" : "new";
        var request = chat(question);
        if (existing) {
            var first = mvc.perform(chat("first")).andExpect(status().isOk()).andReturn().getResponse();
            long id = JsonMapper.builder().build()
                    .readTree(first.getContentAsString()).get("sessionId").asLong();
            request.cookie(MockCookie.parse(first.getHeader("Set-Cookie"))).content("""
                    {"courseId":1,"message":"continuation","sessionId":%d}
                    """.formatted(id));
        }
        String answer = "failed reply to " + question;
        doReturn(answer).when(groq).generateAnswer(isNull(), anyList(), eq(question));
        doThrow(new DataIntegrityViolationException("private")).when(messages)
                .save(argThat(message -> answer.equals(message.getContent())));
        clearInvocations(transactions, groq, messages);
        mvc.perform(request).andExpect(status().isInternalServerError())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.error").value("The server could not complete the request."));
        var order = inOrder(groq, transactions, messages);
        order.verify(groq).generateAnswer(isNull(), anyList(), eq(question));
        order.verify(transactions).getTransaction(any());
        order.verify(messages).save(argThat(m -> question.equals(m.getContent())));
        order.verify(messages).save(argThat(m -> answer.equals(m.getContent())));
        order.verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }
}
