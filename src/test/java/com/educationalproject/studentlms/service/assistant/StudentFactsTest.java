package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.StudentViews.MyAssessment;
import com.educationalproject.studentlms.dto.StudentViews.MySubmission;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The sums the assistant is given, so that it does not have to do them. */
class StudentFactsTest {

    private static MyAssessment work(String title, String weight, String score) {
        MySubmission s = score == null ? null
                : new MySubmission(1, "GRADED", null, false, new BigDecimal(score), "private feedback", null, null, List.of(), 0, false);
        return new MyAssessment(1, title, null, "HOMEWORK", new BigDecimal("50"), new BigDecimal(weight), null, s);
    }

    private static String grades(MyAssessment... work) {
        StringBuilder out = new StringBuilder();
        StudentFacts.grades(out, List.of(work));
        return out.toString();
    }

    @Test
    void saysWhatIsStillNeededToPass() {
        // 20 of 50 at 40% = 16 points; 44 missing out of 60 = 73.33..., rounded up so that it is really enough
        assertThat(grades(work("Midterm", "40.00", "20.00"), work("Final", "60.00", null)))
                .contains("Midterm (HOMEWORK, 40% of the grade): scored 20 of 50")
                .contains("Points earned so far: 16; not graded yet: 60% of the grade")
                .contains("at least 73.4% in the work not graded yet")
                .doesNotContain("private feedback");
    }

    @Test
    void saysWhenItIsAlreadyDecided() {
        assertThat(grades(work("Midterm", "50", "5"), work("Final", "50", null))).contains("Cannot reach 60 points any more");
        assertThat(grades(work("Midterm", "70", "45"), work("Final", "30", null))).contains("Already has enough points");
        assertThat(grades(work("Midterm", "50", "10"), work("Final", "50", null))).contains("at least 100%");
    }

    @Test
    void doesNotGuessWhenTheWeightsAreIncomplete() {
        assertThat(grades(work("Quiz", "20", "50"))).contains("add up to 20%").doesNotContain("to pass\n  Needs").doesNotContain("Cannot reach");
        assertThat(grades()).contains("No assessments yet");
    }
}
