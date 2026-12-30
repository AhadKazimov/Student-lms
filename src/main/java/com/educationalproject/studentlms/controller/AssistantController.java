package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AssistantViews.Answer;
import com.educationalproject.studentlms.dto.AssistantViews.AskRequest;
import com.educationalproject.studentlms.dto.AssistantViews.AssistantInfo;
import com.educationalproject.studentlms.dto.AssistantViews.RulesRequest;
import com.educationalproject.studentlms.dto.AssistantViews.RulesView;
import com.educationalproject.studentlms.service.UniversityRulesService;
import com.educationalproject.studentlms.service.assistant.AssistantService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** The university's rules, and the assistant that answers students' questions about them. */
@RestController
public class AssistantController {

    private final AssistantService assistant;
    private final UniversityRulesService rules;

    public AssistantController(AssistantService assistant, UniversityRulesService rules) {
        this.assistant = assistant;
        this.rules = rules;
    }

    @GetMapping("/api/student/assistant")
    public AssistantInfo info(Authentication authentication) {
        return assistant.info(authentication.getName());
    }

    @PostMapping("/api/student/assistant")
    public Answer ask(@RequestBody AskRequest request, Authentication authentication) {
        return assistant.ask(authentication.getName(), request);
    }

    @GetMapping("/api/admin/university-rules")
    public RulesView universityRules() {
        return rules.get();
    }

    @PutMapping("/api/admin/university-rules")
    public RulesView changeUniversityRules(@RequestBody RulesRequest request) {
        return rules.update(request);
    }
}
