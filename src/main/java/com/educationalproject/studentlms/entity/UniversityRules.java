package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The university's own rules, written by staff. There is one row, id 1; its text is empty until they write it. */
@Entity
@Table(name = "university_rules")
@Getter
@Setter
@NoArgsConstructor
public class UniversityRules {

    public static final Integer ID = 1;

    @Id
    private Integer id;

    /** Raised on every change; an edit based on an older version is refused (see Versions). */
    @Version
    private Integer version;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
