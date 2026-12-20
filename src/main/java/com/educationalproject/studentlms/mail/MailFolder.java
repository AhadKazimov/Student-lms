package com.educationalproject.studentlms.mail;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * For trying email on one computer without a mail server: with app.mail.save-to set to a folder, every email is
 * written there as a .eml file (which Windows opens in Mail or Outlook) instead of being sent. Nothing leaves the
 * computer. Off when the setting is empty.
 */
@Component
public class MailFolder {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final Path folder;
    private final Clock clock;
    private final AtomicInteger counter = new AtomicInteger();

    public MailFolder(@Value("${app.mail.save-to:}") String folder, Clock clock) {
        this.folder = folder == null || folder.isBlank() ? null : Path.of(folder.trim());
        this.clock = clock;
    }

    public boolean on() {
        return folder != null;
    }

    /** Writes the email as a .eml file and returns where. */
    public Path save(String from, String to, String subject, String body) {
        try {
            Files.createDirectories(folder);
            MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
            message.setFrom(new InternetAddress(from));
            message.setRecipients(MimeMessage.RecipientType.TO, InternetAddress.parse(to));
            message.setSubject(subject, "UTF-8");
            message.setText(body, "UTF-8");
            message.setSentDate(Date.from(clock.instant()));
            message.saveChanges();
            String who = to.replaceAll("@.*$", "").replaceAll("[^A-Za-z0-9._-]", "_");
            Path file = folder.resolve(STAMP.format(LocalDateTime.now(clock)) + "_"
                    + String.format("%04d", counter.incrementAndGet() % 10000) + "_" + who + ".eml");
            try (OutputStream out = Files.newOutputStream(file)) {
                message.writeTo(out);
            }
            return file;
        } catch (IOException | jakarta.mail.MessagingException e) {
            throw new IllegalStateException("Could not save the email in " + folder + ": " + e.getMessage(), e);
        }
    }
}
