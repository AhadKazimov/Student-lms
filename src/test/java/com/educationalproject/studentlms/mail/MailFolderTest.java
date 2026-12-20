package com.educationalproject.studentlms.mail;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** app.mail.save-to: emails become .eml files, written in UTF-8 so Azerbaijani and Russian read right. */
class MailFolderTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-20T10:15:30Z"), ZoneId.of("Asia/Baku"));

    @Test
    void savesEachEmailAsAFileAMailProgramCanOpen(@TempDir Path dir) throws Exception {
        Path folder = dir.resolve("mail-out");
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> smtp = mock(ObjectProvider.class);
        MailSettings settings = new MailSettings(true, "Student LMS <no-reply@localhost>", "http://localhost:8080");
        SmtpMailGateway gateway = new SmtpMailGateway(smtp, settings, new MailFolder(folder.toString(), clock));

        gateway.send("aysel.mammadli@sample.university.edu", "Новое задание: Quiz 1 (CS101)", "Salam, Aysel!\n\nƏ ə Ş ş — тест.");
        gateway.send("leyla@sample.university.edu", "Second", "Two");

        verifyNoInteractions(smtp);
        List<Path> files;
        try (var list = Files.list(folder)) {
            files = list.sorted().toList();
        }
        assertThat(files).hasSize(2);
        assertThat(files.get(0).getFileName().toString())
                .isEqualTo("2026-12-20_14-15-30_0001_aysel.mammadli.eml");

        MimeMessage read;
        try (InputStream in = Files.newInputStream(files.get(0))) {
            read = new MimeMessage(Session.getInstance(new Properties()), in);
        }
        assertThat(read.getSubject()).isEqualTo("Новое задание: Quiz 1 (CS101)");
        assertThat(((InternetAddress) read.getAllRecipients()[0]).getAddress()).isEqualTo("aysel.mammadli@sample.university.edu");
        assertThat(((InternetAddress) read.getFrom()[0]).getPersonal()).isEqualTo("Student LMS");
        assertThat(((String) read.getContent()).replace("\r\n", "\n")).isEqualTo("Salam, Aysel!\n\nƏ ə Ş ş — тест.");
    }

    @Test
    void offWhenTheSettingIsEmpty() {
        assertThat(new MailFolder("", clock).on()).isFalse();
        assertThat(new MailFolder("  ", clock).on()).isFalse();
        assertThat(new MailFolder(null, clock).on()).isFalse();
    }
}
