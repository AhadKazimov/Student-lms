package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.AssistantViews.Answer;
import com.educationalproject.studentlms.dto.AssistantViews.AskRequest;
import com.educationalproject.studentlms.dto.AssistantViews.AssistantInfo;
import com.educationalproject.studentlms.dto.AssistantViews.Exchange;
import com.educationalproject.studentlms.dto.AssistantViews.RulesView;
import com.educationalproject.studentlms.service.AttendanceWarning;
import com.educationalproject.studentlms.service.UniversityRulesService;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Answers a student's question from the university's rules, the rules this app enforces, and the student's own figures.
 * Nothing of the conversation is stored or logged. Each question costs money, so there is a limit per student and day,
 * counted in this server's memory like the login attempts.
 */
@Service
public class AssistantService {

    static final int MAX_QUESTION = 1_000;
    /** Only the latest part of a long conversation goes along. */
    static final int MAX_EARLIER = 6;
    private static final int MAX_ANSWER = 20_000;
    /** An answer takes seconds and may hold a database connection meanwhile: leave most of them for everyone else. */
    private static final int AT_ONCE = 4;

    private record Used(LocalDate day, int count) {
    }

    private final AssistantModel model;
    private final StudentFacts facts;
    private final UniversityRulesService rules;
    private final AttendanceWarning attendance;
    private final Clock clock;
    private final int perDay;
    private final Map<String, Used> used = new ConcurrentHashMap<>();
    private final Semaphore running = new Semaphore(AT_ONCE);

    public AssistantService(AssistantModel model, StudentFacts facts, UniversityRulesService rules,
                            AttendanceWarning attendance, Clock clock,
                            @Value("${app.assistant.questions-per-day:20}") int perDay) {
        this.model = model;
        this.facts = facts;
        this.rules = rules;
        this.attendance = attendance;
        this.clock = clock;
        this.perDay = perDay;
    }

    public AssistantInfo info(String email) {
        RulesView r = rules.get();
        return new AssistantInfo(model.enabled(), left(email), r.text(), r.updatedAt());
    }

    public Answer ask(String email, AskRequest request) {
        if (!model.enabled()) {
            throw new AssistantUnavailableException("The assistant is not set up on this server");
        }
        String question = InputValidation.requireText(request.question(), "question", MAX_QUESTION);
        List<Exchange> earlier = request.earlier() == null ? List.of() : request.earlier();
        earlier = earlier.subList(Math.max(0, earlier.size() - MAX_EARLIER), earlier.size()).stream()
                .map(e -> new Exchange(InputValidation.requireText(e.question(), "question", MAX_QUESTION),
                        InputValidation.requireText(e.answer(), "answer", MAX_ANSWER))).toList();
        if (!running.tryAcquire()) {
            throw new AssistantUnavailableException("The assistant is busy right now. Try again in a minute.");
        }
        try {
            count(email, 1);
            try {
                AssistantModel.Reply reply = model.answer(instructions(), facts.of(email), earlier, question);
                return new Answer(reply.answer(), reply.page(), reply.open(), left(email));
            } catch (RuntimeException e) {
                count(email, -1); // no answer, not counted
                throw e;
            }
        } finally {
            running.release();
        }
    }

    private int left(String email) {
        Used u = used.get(email);
        return Math.max(0, perDay - (u == null || !u.day().equals(LocalDate.now(clock)) ? 0 : u.count()));
    }

    private void count(String email, int change) {
        LocalDate today = LocalDate.now(clock);
        used.values().removeIf(u -> !u.day().equals(today));
        used.compute(email, (k, u) -> {
            int before = u == null ? 0 : u.count();
            if (change > 0 && before >= perDay) {
                throw new IllegalStateException("You have asked the most questions allowed today (" + perDay + "). You can ask again tomorrow.");
            }
            return new Used(today, Math.max(0, before + change));
        });
    }

    private String instructions() {
        String own = rules.get().text();
        return """
                You are the assistant inside a university's learning management system (LMS). Students ask you about the \
                university's rules and about where they stand in their own courses.

                How to answer:
                - Answer only from the university rules, the LMS rules and the student's data below. If they do not say, \
                tell the student that you don't know and that the registrar's office can help. Never guess a rule, a \
                deadline or a document that is needed.
                - Where a rule applies to the student's own situation, say what it means for them, with their own numbers.
                - You only give information. You cannot excuse an absence, allow an exam or change a grade, so never \
                promise a decision: say who decides.
                - If the university rules and the LMS rules disagree, give both and send the student to the registrar's office.
                - If a student sounds distressed, be kind and point them to a person at the university.
                - For anything else than studying at this university, say in one sentence that you can't help with it. \
                Don't do homework.
                - Reply in the language of the question. Be brief and plain: a few short sentences, or lines that \
                start with "- ". No headings, tables, bold or other Markdown.

                Pages: with each answer you can name one page of the LMS, or "none".
                - dashboard: today's classes, deadlines and news. timetable: the week's classes. courses: my courses, their \
                assessments, materials and handing in work. enroll: join or drop a course. study_plan: the courses of the \
                degree and which are passed. attendance: absences per course. transcript: final grades and GPA, to print. \
                messages: write to a teacher. notifications: news about my courses. account: password, email and language. \
                rules: the full text of the university rules.
                - Name a page when it helps with the question. The student then gets a button to it, so don't describe the way there.
                - Set open to true only if the student asks to go to, open or see a page. It then opens by itself: say so \
                in a few words, such as "Here is your timetable."

                LMS RULES (enforced by the system)
                - A course's final grade is the sum of score / most points x weight over its assessments. Work not handed in counts 0.
                - Letters: A from 90, B from 80, C from 70, D from 60, otherwise F. 60 points (D) pass the course.
                - GPA: A=4, B=3, C=2, D=1, F=0, weighted by credits. Of a repeated course only the better grade counts.
                - Absences: at %d%% of the marked classes the student and the teachers are warned. Late and excused do not count \
                as absent. The teacher marks a class as excused.
                - Exam retake: after the final grades are submitted, the registrar's office may let an active student who failed take \
                only the final exam again, once per course, if full marks in it would be enough to pass. The better exam score counts.
                - Repeating a course: possible after a D or F, not after C or better.
                - Work can be handed in after its due date; it is then marked as late.
                - After the last day to drop a course, only the registrar's office can take a student out of it.

                UNIVERSITY RULES (written by the university's staff)
                %s
                """.formatted(attendance.percent(), own.isBlank()
                ? "Nobody has entered them yet. For anything the LMS rules do not cover, send the student to the registrar's office." : own);
    }
}
