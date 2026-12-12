package com.educationalproject.studentlms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;

/** A kind of email a user has turned off. */
@Entity
@Table(name = "email_opt_outs")
@IdClass(EmailOptOut.Key.class)
@Getter
@Setter
@NoArgsConstructor
public class EmailOptOut {

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @Id
    @Column(length = 40)
    private String kind;

    public EmailOptOut(Integer userId, String kind) {
        this.userId = userId;
        this.kind = kind;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Key implements Serializable {
        private Integer userId;
        private String kind;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(userId, k.userId) && Objects.equals(kind, k.kind);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, kind);
        }
    }
}
