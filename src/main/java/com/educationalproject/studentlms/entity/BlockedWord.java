package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A word or phrase messages may not contain. A trailing * matches any word starting with it. */
@Entity
@Table(name = "blocked_words")
@Getter
@Setter
@NoArgsConstructor
public class BlockedWord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "word", nullable = false, length = 100)
    private String word;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
