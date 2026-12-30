package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class AssistantViews {

    private AssistantViews() {
    }

    public record RulesView(String text, LocalDateTime updatedAt, Integer version) {
    }

    /** An empty text is allowed: it takes the rules away. */
    public record RulesRequest(String text, Integer version) {
    }

    /** enabled: whether questions can be asked; left: how many more today. The rules can always be read. */
    public record AssistantInfo(boolean enabled, int left, String rules, LocalDateTime rulesUpdatedAt) {
    }

    /** An earlier question of this conversation and its answer. */
    public record Exchange(String question, String answer) {
    }

    /** The browser keeps the conversation and sends it back; the server stores none of it. */
    public record AskRequest(String question, List<Exchange> earlier) {
    }

    public record Answer(String answer, int left) {
    }
}
