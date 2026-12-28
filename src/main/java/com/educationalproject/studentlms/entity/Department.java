package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Table(name = "departments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Department {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Raised on every change; an edit based on an older version is refused (see Versions). */
    @jakarta.persistence.Version
    private Integer version;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(unique = true, length = 20)
    private String code;
}