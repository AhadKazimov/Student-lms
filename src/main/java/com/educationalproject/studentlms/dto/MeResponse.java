package com.educationalproject.studentlms.dto;

/** The logged-in user. studentId or teacherId is set for those roles, otherwise null. language: of their emails. */
public record MeResponse(Integer id, String firstName, String lastName, String email, String role,
                         Integer studentId, Integer teacherId, boolean mustChangePassword,
                         String language) {
}
