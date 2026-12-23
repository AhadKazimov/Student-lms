package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** The bytes of a submission's file, apart from its name and size so that lists never load them. */
@Entity
@Table(name = "submission_file_contents")
@Getter
@Setter
public class SubmissionFileContent {

    /** The SubmissionFile's id. */
    @Id
    @Column(name = "file_id")
    private Integer fileId;

    @Column(nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] content;
}
