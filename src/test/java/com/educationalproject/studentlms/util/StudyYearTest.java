package com.educationalproject.studentlms.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class StudyYearTest {

    @ParameterizedTest
    @CsvSource({
            "2026-07-31, 2026, ",   // admitted, not started yet
            "2026-08-01, 2026, 1",
            "2026-12-31, 2026, 1",
            "2027-01-01, 2026, 1",  // a new calendar year is not a new study year
            "2027-07-31, 2026, 1",
            "2027-08-01, 2026, 2",
            "2026-10-05, 2023, 4",
            "2026-10-05, 2019, 8",
            "2026-10-05, 2018, ",   // long over
    })
    void goesUpEveryAugust(LocalDate date, Integer admitted, Integer expected) {
        assertThat(StudyYear.on(date, admitted)).isEqualTo(expected);
    }

    @Test
    void unknownWithoutADateOrAnAdmissionYear() {
        assertThat(StudyYear.on(null, 2026)).isNull();
        assertThat(StudyYear.on(LocalDate.of(2026, 10, 5), null)).isNull();
    }
}
