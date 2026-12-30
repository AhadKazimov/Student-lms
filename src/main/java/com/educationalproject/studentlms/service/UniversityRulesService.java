package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AssistantViews.RulesRequest;
import com.educationalproject.studentlms.dto.AssistantViews.RulesView;
import com.educationalproject.studentlms.entity.UniversityRules;
import com.educationalproject.studentlms.repository.UniversityRulesRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.Versions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/** The university's own rules: admins and registrars write them, students read them and ask the assistant about them. */
@Service
public class UniversityRulesService {

    /** In any script this fits the TEXT column (64 KB), and it keeps each question to the assistant affordable. */
    static final int MAX_LENGTH = 20_000;

    private final UniversityRulesRepository repository;
    private final AuditService audit;
    private final Clock clock;

    public UniversityRulesService(UniversityRulesRepository repository, AuditService audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public RulesView get() {
        return view(rules());
    }

    @Transactional
    public RulesView update(RulesRequest request) {
        UniversityRules rules = rules();
        Versions.check(rules.getVersion(), request.version());
        String text = InputValidation.optionalText(request.text(), "text", MAX_LENGTH);
        text = text == null ? "" : text;
        if (!text.equals(rules.getText())) {
            int before = rules.getText().length();
            rules.setText(text);
            rules.setUpdatedAt(LocalDateTime.now(clock).withNano(0));
            repository.saveAndFlush(rules);
            audit.record(event("UNIVERSITY_RULES_CHANGED", "rules", rules.getId())
                    .before(values("characters", before)).after(values("characters", text.length())));
        }
        return view(rules);
    }

    private UniversityRules rules() {
        return repository.findById(UniversityRules.ID)
                .orElseThrow(() -> new IllegalStateException("The university rules are missing from the database"));
    }

    private static RulesView view(UniversityRules r) {
        return new RulesView(r.getText(), r.getUpdatedAt(), r.getVersion());
    }
}
