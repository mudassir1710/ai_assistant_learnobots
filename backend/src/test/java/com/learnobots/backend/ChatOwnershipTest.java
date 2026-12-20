package com.learnobots.backend;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.repository.ChatMessageRepository;
import com.learnobots.backend.repository.ChatSessionRepository;
import com.learnobots.backend.repository.MessageSourceRepository;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.service.ChatTurn;
import com.learnobots.backend.service.CourseRetriever;
import com.learnobots.backend.service.ForbiddenException;
import com.learnobots.backend.service.GroqService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(OfflineChatServer.Config.class)
@TestPropertySource(properties = "chat.allow-loopback-http=true")
class ChatOwnershipTest {
    private static final String ORIGIN = "http://localhost:5173";
    private static final String CHAT = "/api/chat";
    private static final String SESSIONS = CHAT + "/sessions";
    private static final String NAME = "learnobots_chat";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired GroqService groq;
    @Autowired CourseRetriever retriever;
    @Autowired MessageSourceRepository sources;
    private MockMvc mvc;

    @BeforeEach
    void setUp(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        clearCalls();
    }

    private void clearCalls() {
        clearInvocations(sessions, messages, groq, retriever, sources);
    }

    private static MockHttpServletRequestBuilder chat(Long session, Long learner) {
        return post(CHAT).header("Origin", ORIGIN).contentType("application/json").content("""
                {"courseId":1,"sessionId":%s,"learnerId":%s,"message":"Hello"}
                """.formatted(session, learner));
    }

    private static String history(long id) {
        return SESSIONS + "/" + id + "/messages";
    }

    private record Browser(long id, Cookie cookie) {}

    private Browser start(Long learner) throws Exception {
        var response = mvc.perform(chat(null, learner)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(jsonPath("$.answer").value("Offline answer. Prior messages: 0"))
                .andReturn().getResponse();
        var cookie = MockCookie.parse(response.getHeader("Set-Cookie"));
        var body = JSON.readTree(response.getContentAsString());
        assertEquals(4, body.size());
        assertFalse(body.toString().contains(cookie.getValue()));
        return new Browser(body.get("sessionId").asLong(), cookie);
    }

    @Test
    void anonymousSessionReceivesHostOnlyCookieAndOnlyDigestIsStored() throws Exception {
        Instant before = Instant.now();
        Browser a = start(null);
        MockCookie cookie = (MockCookie) a.cookie();
        assertEquals(NAME, cookie.getName());
        assertTrue(cookie.getValue().matches("[0-9a-f]{64}"));
        assertNull(cookie.getDomain());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.getSecure());
        assertEquals("Strict", cookie.getSameSite());
        assertEquals("/api/chat", cookie.getPath());
        assertEquals(30 * 86400, cookie.getMaxAge());

        ChatSession row = sessions.findById(a.id()).orElseThrow();
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                cookie.getValue().getBytes(StandardCharsets.US_ASCII));
        assertArrayEquals(digest, row.getOwnerTokenHash());
        assertFalse(row.getOwnerExpiresAt().isBefore(before.plus(30, ChronoUnit.DAYS)));
        assertFalse(row.getOwnerExpiresAt().isAfter(Instant.now().plus(30, ChronoUnit.DAYS)));
        assertFalse(JSON.writeValueAsString(row).contains("owner"));
    }

    @Test
    void followUpUsesHistoryAndAnotherNewChatReusesOriginalExpiry() throws Exception {
        Browser a = start(null);
        clearCalls();
        mvc.perform(chat(a.id(), null).cookie(a.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(a.id()))
                .andExpect(jsonPath("$.answer").value("Offline answer. Prior messages: 2"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(groq).generateAnswer(null, List.of(new ChatTurn("student", "Hello"),
                new ChatTurn("assistant", "Offline answer. Prior messages: 0")), "Hello");
        verify(sessions, never()).save(any());

        var response = mvc.perform(chat(null, 9L).cookie(a.cookie())).andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie")).andReturn().getResponse();
        var otherId = JSON.readTree(response.getContentAsString()).get("sessionId").asLong();
        assertNotEquals(a.id(), otherId);
        var first = sessions.findById(a.id()).orElseThrow();
        var other = sessions.findById(otherId).orElseThrow();
        assertArrayEquals(first.getOwnerTokenHash(), other.getOwnerTokenHash());
        assertEquals(first.getOwnerExpiresAt(), other.getOwnerExpiresAt());
        assertEquals(9L, other.getLearnerId());
    }

    @Test
    void switchingLearnersOnOneBrowserKeepsSessionsAndMessagesSeparate() throws Exception {
        Browser first = start(9L);
        var response = mvc.perform(chat(null, 10L).cookie(first.cookie()))
                .andExpect(status().isOk()).andExpect(header().doesNotExist("Set-Cookie"))
                .andReturn().getResponse();
        long second = JSON.readTree(response.getContentAsString()).get("sessionId").asLong();
        mvc.perform(get(SESSIONS).cookie(first.cookie()).param("learnerId", "9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(first.id()));
        mvc.perform(get(SESSIONS).cookie(first.cookie()).param("learnerId", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(second));
        clearCalls();
        denied(mvc.perform(chat(first.id(), 10L).cookie(first.cookie())));
        denied(mvc.perform(chat(second, 9L).cookie(first.cookie())));
        denied(mvc.perform(get(history(second)).param("learnerId", "9").cookie(first.cookie())));
        assertNoChatWork();
        mvc.perform(chat(first.id(), 9L).cookie(first.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Offline answer. Prior messages: 2"));
        mvc.perform(get(history(second)).param("learnerId", "10").cookie(first.cookie()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void secondValidBrowserCannotContinueAnonymousOrLinkedChat() throws Exception {
        Browser a = start(null);
        Browser b = start(9L);
        assertFalse(a.cookie().getValue().equals(b.cookie().getValue()));
        clearCalls();
        denied(mvc.perform(chat(a.id(), null).cookie(b.cookie())));
        denied(mvc.perform(chat(b.id(), 9L).cookie(a.cookie())));
        denied(mvc.perform(chat(a.id(), 9L).cookie(a.cookie())));
        denied(mvc.perform(chat(b.id(), null).cookie(b.cookie())));
        denied(mvc.perform(chat(Long.MAX_VALUE, null).cookie(a.cookie())));
        denied(mvc.perform(get(history(a.id())).cookie(a.cookie())));
        denied(mvc.perform(get(history(a.id())).param("learnerId", "9").cookie(a.cookie())));
        assertNoChatWork();
    }

    @Test
    void missingMalformedUnknownDuplicateOrExpiredCookieCannotGrantAccess() throws Exception {
        Browser a = start(9L);
        var row = sessions.findById(a.id()).orElseThrow();
        row.setOwnership(row.getOwnerTokenHash(), Instant.now().minusSeconds(1));
        clearCalls();
        for (Cookie[] cookies : List.of(new Cookie[0], new Cookie[]{new Cookie(NAME, "invalid")},
                new Cookie[]{new Cookie(NAME, "0".repeat(64))}, new Cookie[]{a.cookie()},
                new Cookie[]{a.cookie(), a.cookie()})) {
            var post = chat(a.id(), 9L);
            var list = get(SESSIONS).param("learnerId", "9");
            var read = get(history(a.id())).param("learnerId", "9");
            if (cookies.length > 0) {
                post.cookie(cookies);
                list.cookie(cookies);
                read.cookie(cookies);
            }
            denied(mvc.perform(post));
            denied(mvc.perform(list));
            denied(mvc.perform(read));
        }
        verify(sessions, never()).findById(anyLong());
        assertNoChatWork();
    }

    @Test
    void unknownCookieIsReplacedOnlyWhenStartingANewConversation() throws Exception {
        Cookie unknown = new Cookie(NAME, "0".repeat(64));
        var response = mvc.perform(chat(null, null).cookie(unknown)).andExpect(status().isOk())
                .andReturn().getResponse();
        var replacement = MockCookie.parse(response.getHeader("Set-Cookie"));
        assertFalse(unknown.getValue().equals(replacement.getValue()));
        long id = JSON.readTree(response.getContentAsString()).get("sessionId").asLong();
        clearCalls();
        denied(mvc.perform(chat(id, null).cookie(unknown)));
        denied(mvc.perform(chat(id, null).cookie(replacement, unknown)));
        assertNoChatWork();
    }

    @Test
    void historyRequiresBothBrowserAndLearnerAndReturnsOnlyDtoFields() throws Exception {
        Browser a = start(9L);
        Browser b = start(9L);
        mvc.perform(chat(null, null).cookie(a.cookie())).andExpect(status().isOk());
        mvc.perform(get(SESSIONS).param("learnerId", "9").cookie(a.cookie()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].length()").value(3))
                .andExpect(jsonPath("$[0].id").value(a.id()));
        mvc.perform(get(SESSIONS).param("learnerId", "8").cookie(a.cookie()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(SESSIONS).cookie(a.cookie())).andExpect(status().isBadRequest());
        mvc.perform(get(history(a.id())).param("learnerId", "9").cookie(a.cookie()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].length()").value(5))
                .andExpect(jsonPath("$[0].content").value("Hello"));
        clearCalls();
        denied(mvc.perform(get(history(a.id())).param("learnerId", "9").cookie(b.cookie())));
        denied(mvc.perform(get(history(a.id())).param("learnerId", "8").cookie(a.cookie())));
        denied(mvc.perform(get(history(a.id())).cookie(a.cookie())));
        assertNoChatWork();
        mvc.perform(chat(a.id(), 9L).cookie(a.cookie())).andExpect(status().isOk());
    }

    private static void denied(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(content().json("""
                        {"error":"This chat is unavailable. Start a new chat."}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    private void assertNoChatWork() {
        verifyNoInteractions(messages, groq, retriever, sources);
        verify(sessions, never()).save(any());
    }

    @Test
    void onlyTrustedPreflightAllowsCredentials() throws Exception {
        mvc.perform(options(CHAT).header("Origin", ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options(CHAT).header("Origin", "http://localhost:5174")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        verifyNoInteractions(sessions);
        assertNoChatWork();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5174", "https://example.invalid", "null", ""})
    void untrustedOrMissingOriginCannotPostEvenWithValidCookie(String origin) throws Exception {
        Browser a = start(null);
        clearCalls();
        var request = post(CHAT).contentType("application/json").cookie(a.cookie())
                .content("{\"courseId\":1,\"message\":\"Hi\",\"sessionId\":" + a.id() + "}");
        if (!origin.isEmpty()) request.header("Origin", origin);
        mvc.perform(request).andExpect(status().isForbidden());
        verifyNoInteractions(sessions);
        assertNoChatWork();
    }

    @Test
    void onlyJsonAndExplicitLoopbackHttpAllowed() throws Exception {
        mvc.perform(chat(null, null).contentType("text/plain"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(chat(null, null).with(r -> { r.setRemoteAddr("192.0.2.1"); return r; }))
                .andExpect(status().isForbidden());
        mvc.perform(chat(null, null).with(r -> { r.setLocalAddr("192.0.2.1"); return r; }))
                .andExpect(status().isForbidden());
        mvc.perform(chat(null, null).with(r -> { r.setServerName("example.invalid"); return r; }))
                .andExpect(status().isForbidden());
        var local = new MockHttpServletRequest();
        local.addHeader("Origin", ORIGIN);
        assertThrows(ForbiddenException.class,
                () -> new ChatOwnership(sessions, new FrontendOrigins(ORIGIN), false).forPost(local, true, new HttpHeaders()));
        verifyNoInteractions(sessions);
        assertNoChatWork();
    }

    @Test
    void sameOriginHttpsAlwaysSetsSecure() throws Exception {
        var result = mvc.perform(post("https://localhost:443/api/chat").secure(true)
                        .header("Origin", "https://localhost").contentType("application/json")
                        .content("{\"courseId\":1,\"message\":\"Hi\"}"))
                .andExpect(status().isOk()).andReturn();
        assertTrue(MockCookie.parse(result.getResponse().getHeader("Set-Cookie")).getSecure());
    }

    @Test
    void unsuccessfulFirstRequestDoesNotInstallACookie() throws Exception {
        mvc.perform(chat(null, 99L)).andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("Set-Cookie"));
        assertNoChatWork();
    }
}
