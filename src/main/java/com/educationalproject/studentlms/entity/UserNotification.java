package com.educationalproject.studentlms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** One line of a user's notifications list. Title and text are in English and translated when read. */
@Entity
@Table(name = "notifications")
@Getter
@Setter
public class UserNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    /** An EmailKind. */
    @Column(nullable = false, length = 40)
    private String kind;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    /** The page of the web app it is about, e.g. /transcript. */
    @Column(nullable = false, length = 200)
    private String path;

    @Column(name = "thread_key", length = 100)
    private String threadKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;
}
