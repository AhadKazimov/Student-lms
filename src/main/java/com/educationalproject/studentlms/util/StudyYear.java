package com.educationalproject.studentlms.util;

import java.time.LocalDate;

/**
 * Which year of study a student is in, counted from the year of admission: it goes up every August, when the next
 * academic year starts. It is worked out when needed and never stored, so nobody has to update it.
 */
public final class StudyYear {

    /** The longest program a study plan can describe; nobody is shown as being in a later year than this. */
    private static final int LAST = 8;

    private StudyYear() {
    }

    /** The calendar year in which the academic year of this date starts: 2026 for October 2026 and for May 2027. */
    public static int academicYear(LocalDate date) {
        return date.getMonthValue() >= 8 ? date.getYear() : date.getYear() - 1;
    }

    /** 1 for the first year; null when it is not known, has not begun yet, or is long over. */
    public static Integer on(LocalDate date, Integer admissionYear) {
        if (date == null || admissionYear == null) {
            return null;
        }
        int year = academicYear(date) - admissionYear + 1;
        return year < 1 || year > LAST ? null : year;
    }
}
