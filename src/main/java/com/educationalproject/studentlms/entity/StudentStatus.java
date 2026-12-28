package com.educationalproject.studentlms.entity;

/** Where a student stands with the university, stored by name in students.status (empty counts as ACTIVE). */
public enum StudentStatus {
    ACTIVE("active"),
    /** Studies again later. */
    ON_LEAVE("on leave"),
    GRADUATED("graduated"),
    /** Left without finishing. */
    WITHDRAWN("withdrawn");

    private final String text;

    StudentStatus(String text) {
        this.text = text;
    }

    /** As it reads in a message. */
    public String text() {
        return text;
    }

    public static StudentStatus of(String stored) {
        return stored == null || stored.isBlank() ? ACTIVE : valueOf(stored);
    }
}
