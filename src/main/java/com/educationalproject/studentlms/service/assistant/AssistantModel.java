package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.AssistantViews.Exchange;

import java.util.List;

/** The language model behind the assistant; see ClaudeAssistantModel. */
public interface AssistantModel {

    /** The student's pages an answer may point to; the web app knows where each one is (AssistantChat.tsx). */
    List<String> PAGES = List.of("dashboard", "timetable", "courses", "enroll", "study_plan", "attendance", "transcript",
            "messages", "notifications", "account", "rules");

    /** page: one of PAGES or null; open: the student asked to be taken there. */
    record Reply(String answer, String page, boolean open) {
    }

    /** Whether it is set up on this server. */
    boolean enabled();

    /**
     * @param rules     instructions and rules, the same for every student
     * @param student   what the server knows about this student
     * @throws AssistantUnavailableException when there is no answer
     */
    Reply answer(String rules, String student, List<Exchange> earlier, String question);
}
