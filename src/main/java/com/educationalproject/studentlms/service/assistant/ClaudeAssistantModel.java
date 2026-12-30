package com.educationalproject.studentlms.service.assistant;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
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

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Asks Claude through Anthropic's API. Off until app.assistant.api-key is set, or app.assistant.enabled for a computer
 * signed in with "ant auth login". It gets no tools, so all it can do is answer.
 */
@Component
public class ClaudeAssistantModel implements AssistantModel {

    private static final Logger log = LoggerFactory.getLogger(ClaudeAssistantModel.class);
    private static final long MAX_TOKENS = 8_000;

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
    public String answer(String rules, String student, List<Exchange> earlier, String question) {
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(model)
                .maxTokens(MAX_TOKENS)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                // The rules are the same for everyone, so they come first and are cached; the student's figures follow.
                .systemOfBetaTextBlockParams(List.of(
                        BetaTextBlockParam.builder().text(rules)
                                .cacheControl(BetaCacheControlEphemeral.builder().build()).build(),
                        BetaTextBlockParam.builder().text(student).build()))
                // If a safety check declines a harmless question, another model answers it.
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault();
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
        if (BetaStopReason.REFUSAL.equals(stop) || text.isEmpty()) {
            log.warn("Assistant: no answer, stop reason {}", stop);
            throw new AssistantUnavailableException("The assistant could not answer this. Ask it in another way, or ask the registrar's office.");
        }
        return BetaStopReason.MAX_TOKENS.equals(stop) ? text + " …" : text;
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
