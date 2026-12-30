package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.AssistantViews.Exchange;

import java.util.List;

/** The language model behind the assistant; see ClaudeAssistantModel. */
public interface AssistantModel {

    /** Whether it is set up on this server. */
    boolean enabled();

    /**
     * @param rules     instructions and rules, the same for every student
     * @param student   what the server knows about this student
     * @throws AssistantUnavailableException when there is no answer
     */
    String answer(String rules, String student, List<Exchange> earlier, String question);
}
