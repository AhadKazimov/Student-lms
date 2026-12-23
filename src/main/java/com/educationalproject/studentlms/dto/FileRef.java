package com.educationalproject.studentlms.dto;

/** A file handed in with a submission; its content is at GET /api/submission-files/{id}. */
public record FileRef(Integer id, String name, long size) {
}
