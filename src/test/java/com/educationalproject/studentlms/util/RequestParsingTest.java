package com.educationalproject.studentlms.util;

import com.educationalproject.studentlms.entity.Attendance.AttendanceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestParsingTest {

    // ---------- parseEnum ----------

    @ParameterizedTest
    @ValueSource(strings = {"LATE", "late", "Late", "  late  "})
    void enumIgnoresCaseAndSpaces(String value) {
        assertThat(RequestParsing.parseEnum(AttendanceStatus.class, value, "status")).isEqualTo(AttendanceStatus.LATE);
    }

    @Test
    void unknownEnumListsAllowedValues() {
        assertThatThrownBy(() -> RequestParsing.parseEnum(AttendanceStatus.class, "sick", "status"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status must be one of PRESENT, ABSENT, LATE, EXCUSED");
    }

    @Test
    void worksWithJdkEnums() {
        assertThat(RequestParsing.parseEnum(DayOfWeek.class, "friday", "dayOfWeek")).isEqualTo(DayOfWeek.FRIDAY);
        assertThatThrownBy(() -> RequestParsing.parseEnum(DayOfWeek.class, "Fri", "dayOfWeek"))
                .hasMessage("dayOfWeek must be one of MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void missingEnumIsRequired(String value) {
        assertThatThrownBy(() -> RequestParsing.parseEnum(AttendanceStatus.class, value, "status"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status is required");
    }

    // ---------- dates and times ----------

    @Test
    void validDateTimeAndDateTime() {
        assertThat(RequestParsing.parseDate(" 2026-12-31 ", "date")).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(RequestParsing.parseTime("09:30", "startTime")).isEqualTo(LocalTime.of(9, 30));
        assertThat(RequestParsing.parseDateTime("2026-12-31T23:59", "dueDate"))
                .isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13-40", "31/12/2026", "tomorrow", "2026-02-30"})
    void invalidDate(String value) {
        assertThatThrownBy(() -> RequestParsing.parseDate(value, "date"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("date must be a date like 2026-12-31");
    }

    @ParameterizedTest
    @ValueSource(strings = {"25:00", "9.30", "noon", "09:60"})
    void invalidTime(String value) {
        assertThatThrownBy(() -> RequestParsing.parseTime(value, "startTime"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("startTime must be a time like 09:30");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-31", "2026-12-31 23:59", "tomorrow"})
    void invalidDateTime(String value) {
        assertThatThrownBy(() -> RequestParsing.parseDateTime(value, "dueDate"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("dueDate must be a date and time like 2026-12-31T23:59");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void missingDateOrTimeIsRequired(String value) {
        assertThatThrownBy(() -> RequestParsing.parseDate(value, "date")).hasMessage("date is required");
        assertThatThrownBy(() -> RequestParsing.parseTime(value, "endTime")).hasMessage("endTime is required");
        assertThatThrownBy(() -> RequestParsing.parseDateTime(value, "dueDate")).hasMessage("dueDate is required");
    }
}
