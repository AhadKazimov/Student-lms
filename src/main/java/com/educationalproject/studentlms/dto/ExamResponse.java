package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ExamResponse {
    private Integer examId;
    private Integer courseSectionId;
    private String courseCode;
    private Integer teacherId;
    private String examType;
    private String fileUrl;
    private java.util.List<FileRef> files = java.util.List.of();
    private String status;
    private String adminComment;
}