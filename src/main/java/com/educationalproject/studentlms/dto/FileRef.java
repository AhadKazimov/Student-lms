package com.educationalproject.studentlms.dto;

/** A file of a submission, a material or an exam paper; its content is at GET /api/files/{id}. */
public record FileRef(Integer id, String name, long size) {
}
