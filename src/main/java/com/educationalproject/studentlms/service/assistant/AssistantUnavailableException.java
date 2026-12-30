package com.educationalproject.studentlms.service.assistant;

/** The assistant has no answer now, through no fault of the student: 503. */
public class AssistantUnavailableException extends RuntimeException {

    public AssistantUnavailableException(String message) {
        super(message);
    }
}
