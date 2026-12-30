package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.AssistantViews.Exchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The real client against a stand-in for the Claude API on this computer: nothing is sent out and nothing costs money. */
class ClaudeAssistantModelTest {

    HttpServer server;
    int status = 200;
    String reply;
    JsonNode sent;
    String key;
    String beta;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            sent = JsonMapper.builder().build().readTree(exchange.getRequestBody().readAllBytes());
            key = exchange.getRequestHeaders().getFirst("Authorization");
            beta = String.join(",", exchange.getRequestHeaders().getOrDefault("anthropic-beta", List.of()));
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ClaudeAssistantModel model() {
        return new ClaudeAssistantModel("test-key", false, "claude-opus-5-6", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    private static String message(String content, String stopReason) {
        return """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","content":%s,
                 "stop_reason":"%s","stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":5}}""".formatted(content, stopReason);
    }

    private String ask() {
        return model().answer("RULES", "STUDENT", List.of(new Exchange("Salam", "Salam!")), "Keçid balı neçədir?");
    }

    @Test
    void sendsTheRulesTheStudentAndTheConversationAndReadsTheAnswer() {
        reply = message("[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"x\"},{\"type\":\"text\",\"text\":\"60 bal.\"}]", "end_turn");

        assertThat(ask()).isEqualTo("60 bal.");
        assertThat(key).isEqualTo("Bearer test-key");
        assertThat(beta).contains("server-side-fallback");
        assertThat(sent.get("model").asString()).isEqualTo("claude-opus-5-6");
        assertThat(sent.get("system").get(0).get("text").asString()).isEqualTo("RULES");
        assertThat(sent.get("system").get(0).has("cache_control")).isTrue();
        assertThat(sent.get("system").get(1).get("text").asString()).isEqualTo("STUDENT");
        assertThat(sent.get("system").get(1).has("cache_control")).isFalse();
        assertThat(sent.get("messages").size()).isEqualTo(3);
        assertThat(sent.get("messages").get(2).get("role").asString()).isEqualTo("user");
        assertThat(sent.get("messages").get(2).toString()).contains("Keçid balı");
        assertThat(sent.has("tools")).isFalse();
    }

    @Test
    void aDeclinedOrEmptyAnswerIsNoAnswer() {
        reply = message("[]", "refusal");
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class).hasMessageContaining("another way");
        reply = message("[]", "end_turn");
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class);
    }

    @Test
    void anAnswerCutShortSaysSo() {
        reply = message("[{\"type\":\"text\",\"text\":\"First\"}]", "max_tokens");
        assertThat(ask()).isEqualTo("First …");
    }

    @Test
    void problemsWithTheServiceDoNotReachTheStudent() {
        reply = "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"secret detail\"}}";
        status = 401;
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class)
                .hasMessage("The assistant is not available right now. Try again later.");
        status = 400;
        assertThatThrownBy(this::ask).isInstanceOf(AssistantUnavailableException.class).hasMessageNotContaining("secret");
    }

    @Test
    void isOffWithoutAKey() {
        assertThat(new ClaudeAssistantModel(" ", false, "m", "").enabled()).isFalse();
        assertThat(new ClaudeAssistantModel("", true, "m", "").enabled()).isTrue();
        assertThat(model().enabled()).isTrue();
    }
}
