package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ImportViews.ImportReport;
import com.educationalproject.studentlms.dto.ImportViews.ImportResult;
import com.educationalproject.studentlms.dto.ImportViews.RowProblem;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.OneTimeCodes;
import com.educationalproject.studentlms.service.ImportService.Kind;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The CSV import against the real MySQL database: the check saves nothing, the import saves all rows or none.
 * The check always runs in its own transaction, so these tests commit their data (marked with a random tag)
 * and delete all of it afterwards.
 */
@SpringBootTest
class ImportDbTest {

    private static byte[] csv(String... lines) {
        return (String.join("\r\n", lines) + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    @Nested
    class CheckingAndImporting {

        @Autowired ImportService imports;
        @Autowired OneTimeCodes codes;
        @Autowired EntityManager em;
        @Autowired PlatformTransactionManager transactions;
        TransactionTemplate tx;
        DbFixture f;
        String tag;
        Integer adminId;

        @BeforeEach
        void fixtures() {
            tx = new TransactionTemplate(transactions);
            tx.executeWithoutResult(s -> {
                f = new DbFixture(em);
                f.student("Taken");
                User admin = f.user("Admin", User.Role.ADMIN);
                em.flush();
                adminId = admin.getId();
                DbFixture.loginAs(admin);
            });
            tag = f.dept.getCode().substring(1);
        }

        @AfterEach
        void cleanUp() {
            SecurityContextHolder.clearContext();
            String like = "%" + tag + "%";
            tx.executeWithoutResult(s -> {
                em.createQuery("delete from AuditEntry a where a.actorUserId = :a").setParameter("a", adminId).executeUpdate();
                em.createQuery("delete from CourseSection cs where cs.course.id in (select c.id from Course c where c.courseCode like :t)")
                        .setParameter("t", like).executeUpdate();
                em.createQuery("delete from Course c where c.courseCode like :t").setParameter("t", like).executeUpdate();
                // Students and teachers go with their accounts (ON DELETE CASCADE).
                em.createQuery("delete from User u where u.email like :t").setParameter("t", like).executeUpdate();
                em.createQuery("delete from Specialization sp where sp.name like :t").setParameter("t", like).executeUpdate();
                em.createQuery("delete from Department d where d.code like :t").setParameter("t", like).executeUpdate();
                em.createQuery("delete from Semester se where se.name like :t").setParameter("t", like).executeUpdate();
                em.createQuery("delete from AcademicYear y where y.name like :t").setParameter("t", like).executeUpdate();
            });
        }

        private <T> T read(java.util.function.Supplier<T> query) {
            return tx.execute(s -> query.get());
        }

        private String mail(String name) {
            return name + "-" + tag + "@test.invalid";
        }

        private long users(String... emails) {
            return read(() -> em.createQuery("select count(u) from User u where u.email in :e", Long.class)
                    .setParameter("e", List.of(emails)).getSingleResult());
        }

        @Test
        void theCheckReportsEveryProblemWithItsRowAndSavesNothing() {
            byte[] file = csv(
                    "firstName,lastName,email,universityNumber,specialization,admissionYear",
                    "Aysel,Mammadova," + mail("aysel") + ",N1-" + tag + ",Spec " + tag + ",2026",
                    "Kamal,Aliyev," + mail("kamal") + ",N2-" + tag + ",Nowhere,2026",
                    "Aysel,Twice," + mail("aysel") + ",N3-" + tag + ",Spec " + tag + ",2026",
                    "Old,Account," + f.email("Taken") + ",N4-" + tag + ",Spec " + tag + ",2026",
                    "Bad,Year," + mail("bad") + ",N5-" + tag + ",Spec " + tag + ",soon",
                    ",NoName," + mail("noname") + ",N6-" + tag + ",Spec " + tag + ",2026");

            ImportReport report = imports.check(Kind.STUDENTS, "students.csv", file);

            assertThat(report.canImport()).isFalse();
            assertThat(report.rows()).isEqualTo(6);
            assertThat(report.okRows()).isEqualTo(1);
            assertThat(report.problems()).extracting(RowProblem::row, RowProblem::message).containsExactly(
                    org.assertj.core.groups.Tuple.tuple(3L, "Unknown specialization \"Nowhere\"."),
                    org.assertj.core.groups.Tuple.tuple(4L, "Same email as row 2."),
                    org.assertj.core.groups.Tuple.tuple(5L, "An account with this email already exists."),
                    org.assertj.core.groups.Tuple.tuple(6L, "admissionYear must be a whole number, not \"soon\"."),
                    org.assertj.core.groups.Tuple.tuple(7L, "firstName is required."));
            assertThat(users(mail("aysel"), mail("kamal"), mail("bad"))).as("the check saves nothing").isZero();
        }

        @Test
        void aCleanFileCanBeImportedAndEveryNewAccountGetsAWorkingOneTimeCode() {
            byte[] file = csv(
                    "﻿firstName;lastName;email;universityNumber;specialization;admissionYear",
                    "Aysel;Mammadova;" + mail("aysel") + ";N1-" + tag + ";spec " + tag + ";2026",
                    "Kamal;Aliyev;" + mail("kamal") + ";N2-" + tag + ";Spec " + tag + ";2025");

            ImportReport report = imports.check(Kind.STUDENTS, "students.csv", file);
            assertThat(report.canImport()).isTrue();
            assertThat(report.okRows()).isEqualTo(2);

            ImportResult result = imports.importAll(Kind.STUDENTS, "students.csv", file);

            assertThat(result.imported()).isEqualTo(2);
            assertThat(result.accounts()).extracting(a -> a.email()).containsExactly(mail("aysel"), mail("kamal"));
            User aysel = read(() -> em.createQuery("select u from User u where u.email = :e", User.class)
                    .setParameter("e", mail("aysel")).getSingleResult());
            assertThat(aysel.isMustChangePassword()).isTrue();
            assertThat(codes.matches(result.accounts().get(0).code(), aysel.getResetCodeHash())).isTrue();
            Long logged = read(() -> em.createQuery("select count(a) from AuditEntry a where a.action = 'IMPORT'"
                    + " and a.actorUserId = :a", Long.class).setParameter("a", adminId).getSingleResult());
            Long created = read(() -> em.createQuery("select count(a) from AuditEntry a where a.action = 'ACCOUNT_CREATED'"
                    + " and a.actorUserId = :a", Long.class).setParameter("a", adminId).getSingleResult());
            assertThat(logged).as("one IMPORT entry").isEqualTo(1);
            assertThat(created).as("and the usual entry for each account").isEqualTo(2);
        }

        @Test
        void coursesThenTheSectionsThatUseThem() {
            String code = ("I" + tag).toUpperCase(java.util.Locale.ROOT); // course codes are stored in capitals
            byte[] courses = csv("courseCode,courseName,department,credits,description",
                    code + ",Imported,D" + tag + ",6,\"Lists, trees\"");
            assertThat(imports.check(Kind.COURSES, "c.csv", courses).canImport()).isTrue();
            assertThat(imports.importAll(Kind.COURSES, "c.csv", courses).accounts()).isEmpty();

            byte[] sections = csv("courseCode,semester,sectionCode,capacity",
                    code + ",Fall " + tag + ",A,30",
                    code + ",Fall " + tag + ",B,",
                    code + ",Fall " + tag + ",a,10",
                    code + ",Winter,C,10");
            ImportReport bad = imports.check(Kind.SECTIONS, "s.csv", sections);
            assertThat(bad.problems()).extracting(RowProblem::message).containsExactly(
                    "Same section as row 2.", "Unknown semester \"Winter\".");

            byte[] good = csv("courseCode,semester,sectionCode,capacity",
                    code + ",Fall " + tag + ",A,30", code + ",Fall " + tag + ",B,");
            imports.importAll(Kind.SECTIONS, "s.csv", good);
            List<CourseSection> made = read(() -> em.createQuery("select cs from CourseSection cs where cs.course.courseCode = :c"
                    + " order by cs.sectionCode", CourseSection.class).setParameter("c", code).getResultList());
            assertThat(made).extracting(CourseSection::getSectionCode).containsExactly("A", "B");
            assertThat(made.get(1).getCapacity()).isNull();

            // The same sections again: they exist now.
            assertThat(imports.check(Kind.SECTIONS, "s.csv", good).problems()).extracting(RowProblem::message)
                    .containsExactly("Section A of " + code + " already exists in Fall " + tag + ".",
                            "Section B of " + code + " already exists in Fall " + tag + ".");
        }

        @Test
        void teachersNeedAKnownDepartment() {
            byte[] file = csv("firstName,lastName,email,department,specialization",
                    "Rauf,Aliyev," + mail("rauf") + ",D" + tag + ",",
                    "Nora,Huseyn," + mail("nora") + ",Nope,");

            ImportReport report = imports.check(Kind.TEACHERS, "t.csv", file);

            assertThat(report.problems()).extracting(RowProblem::row, RowProblem::message)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(3L, "Unknown department \"Nope\"."));
        }

        @Test
        void fileProblemsAreReportedBeforeAnyRow() {
            ImportReport report = imports.check(Kind.COURSES, "c.csv", csv("courseCode,name,department", "X,Y,Z"));

            assertThat(report.canImport()).isFalse();
            assertThat(report.problems()).isEmpty();
            assertThat(report.fileProblems()).singleElement().asString()
                    .contains("Unknown column \"name\"").contains("Missing column \"courseName\"")
                    .contains("Missing column \"credits\"");
            assertThat(imports.check(Kind.COURSES, "c.csv", csv("courseCode,courseName,department,credits"))
                    .canImport()).as("a header alone has nothing to import").isFalse();
        }
    }

    /** All or nothing needs real commits, so this one is not inside a test transaction; it cleans up after itself. */
    @Nested
    class AllOrNothing {

        @Autowired ImportService imports;
        @Autowired EntityManager em;
        @Autowired PlatformTransactionManager transactions;

        @Test
        void oneBadRowAndNoRowIsSaved() {
            String tag = UUID.randomUUID().toString().substring(0, 8);
            TransactionTemplate tx = new TransactionTemplate(transactions);
            Integer[] ids = tx.execute(s -> {
                Department d = new Department();
                d.setName("Import " + tag);
                d.setCode("M" + tag);
                em.persist(d);
                Specialization sp = new Specialization();
                sp.setName("Import spec " + tag);
                sp.setDepartment(d);
                em.persist(sp);
                return new Integer[] {d.getId(), sp.getId()};
            });
            byte[] file = csv("firstName,lastName,email,universityNumber,specialization,admissionYear",
                    "Aysel,Mammadova,aysel-" + tag + "@test.invalid,A1-" + tag + ",Import spec " + tag + ",2026",
                    "Kamal,Aliyev,kamal-" + tag + "@test.invalid,A2-" + tag + ",Missing spec,2026");
            try {
                assertThatThrownBy(() -> imports.importAll(Kind.STUDENTS, "s.csv", file))
                        .hasMessage("Row 3: Unknown specialization \"Missing spec\". Nothing was imported; check the file again.");

                Long saved = tx.execute(s -> em.createQuery("select count(u) from User u where u.email like :e", Long.class)
                        .setParameter("e", "%-" + tag + "@test.invalid").getSingleResult());
                assertThat(saved).as("row 2 was fine, but it is not saved either").isZero();
            } finally {
                tx.executeWithoutResult(s -> {
                    em.remove(em.find(Specialization.class, ids[1]));
                    em.remove(em.find(Department.class, ids[0]));
                });
            }
        }
    }
}
