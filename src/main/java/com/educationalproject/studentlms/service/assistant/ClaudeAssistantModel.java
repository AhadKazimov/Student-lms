package com.educationalproject.studentlms.service.assistant;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
import com.anthropic.models.beta.messages.BetaJsonOutputFormat;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.educationalproject.studentlms.dto.AssistantViews.Exchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.Collectors;

/**
 * Asks Claude through Anthropic's API. Off until app.assistant.api-key is set, or app.assistant.enabled for a computer
 * signed in with "ant auth login". It gets no tools, so all it can do is
 * answer, and name a page of the app: every reply is JSON of the form in REPLY.
 */
@Component
public class ClaudeAssistantModel implements AssistantModel {

    private static final Logger log = LoggerFactory.getLogger(ClaudeAssistantModel.class);
    private static final long MAX_TOKENS = 8_000;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final BetaJsonOutputFormat REPLY = BetaJsonOutputFormat.builder()
            .schema(BetaJsonOutputFormat.Schema.builder()
                    .putAdditionalProperty("type", JsonValue.from("object"))
                    .putAdditionalProperty("properties", JsonValue.from(Map.of(
                            "answer", Map.of("type", "string"),
                            "page", Map.of("type", "string", "enum",
                                    Stream.concat(Stream.of("none"), PAGES.stream()).toList()),
                            "open", Map.of("type", "boolean"))))
                    .putAdditionalProperty("required", JsonValue.from(List.of("answer", "page", "open")))
                    .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                    .build())
            .build();

    private final String apiKey;
    private final boolean enabled;
    private final String model;
    private final String baseUrl;
    private volatile AnthropicClient client;

    public ClaudeAssistantModel(@Value("${app.assistant.api-key:}") String apiKey,
                                @Value("${app.assistant.enabled:false}") boolean enabled,
                                @Value("${app.assistant.model:claude-opus-5-6}") String model,
                                @Value("${app.assistant.base-url:}") String baseUrl) {
        this.apiKey = apiKey.strip();
        this.enabled = enabled || !this.apiKey.isEmpty();
        this.model = model;
        this.baseUrl = baseUrl.strip();
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public Reply answer(String rules, String student, List<Exchange> earlier, String question) {
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(model)
                .maxTokens(MAX_TOKENS)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).format(REPLY).build())
                // The rules are the same for everyone, so they come first and are cached; the student's figures follow.
                .systemOfBetaTextBlockParams(List.of(
                        BetaTextBlockParam.builder().text(rules)
                                .cacheControl(BetaCacheControlEphemeral.builder().build()).build(),
                        BetaTextBlockParam.builder().text(student).build()));
        if (!model.contains("haiku")) {
            // If a safety check declines a harmless question, another model answers it. Haiku has no such stand-in.
            request.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault();
        }
        for (Exchange e : earlier) {
            request.addUserMessage(e.question()).addAssistantMessage(e.answer());
        }
        request.addUserMessage(question);

        BetaMessage reply;
        try {
            reply = client().beta().messages().create(request.build());
        } catch (UnauthorizedException | PermissionDeniedException e) {
            log.error("Assistant: the Claude API refused the credentials ({}). Check app.assistant.api-key.", e.statusCode());
            throw unavailable();
        } catch (RateLimitException | OverloadedException e) {
            log.warn("Assistant: the Claude API is busy ({})", e.statusCode());
            throw new AssistantUnavailableException("The assistant is busy right now. Try again in a minute.");
        } catch (AnthropicServiceException e) {
            log.error("Assistant: the Claude API answered {}: {}", e.statusCode(), e.getMessage());
            throw unavailable();
        } catch (AnthropicException e) {
            log.error("Assistant: the Claude API could not be reached: {}", e.toString());
            throw unavailable();
        }

        log.info("Assistant: {} input tokens ({} from the cache), {} output tokens", reply.usage().inputTokens(),
                reply.usage().cacheReadInputTokens().orElse(0L), reply.usage().outputTokens());
        BetaStopReason stop = reply.stopReason().orElse(null);
        String text = reply.content().stream().flatMap(b -> b.text().stream()).map(t -> t.text())
                .collect(Collectors.joining()).strip();
        Reply answer = BetaStopReason.END_TURN.equals(stop) ? read(text) : null;
        if (answer == null) {
            // Declined, cut short, or not in the form asked for.
            log.warn("Assistant: no answer, stop reason {}", stop);
            throw new AssistantUnavailableException("The assistant could not answer this. Ask it in another way, or ask the registrar's office.");
        }
        return answer;
    }

    private static Reply read(String text) {
        try {
            JsonNode reply = JSON.readTree(text);
            String answer = reply.path("answer").asString("").strip();
            String page = reply.path("page").asString("");
            page = PAGES.contains(page) ? page : null;
            return answer.isEmpty() ? null : new Reply(answer, page, page != null && reply.path("open").asBoolean(false));
        } catch (JacksonException e) {
            return null;
        }
    }

    private static AssistantUnavailableException unavailable() {
        return new AssistantUnavailableException("The assistant is not available right now. Try again later.");
    }

    private AnthropicClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    var builder = AnthropicOkHttpClient.builder();
                    if (apiKey.isEmpty()) {
                        builder.fromEnv();
                    } else {
                        builder.apiKey(apiKey);
                    }
                    if (!baseUrl.isEmpty()) {
                        builder.baseUrl(baseUrl);
                    }
                    client = builder.timeout(Duration.ofSeconds(60)).maxRetries(1).build();
                }
            }
        }
        return client;
    }
}
