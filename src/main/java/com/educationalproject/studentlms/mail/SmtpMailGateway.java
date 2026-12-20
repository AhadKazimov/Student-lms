package com.educationalproject.studentlms.mail;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends over SMTP with Spring's JavaMailSender, which exists only once spring.mail.host is set; or, with
 * app.mail.save-to set, saves each email in that folder instead (see MailFolder).
 */
@Component
public class SmtpMailGateway implements MailGateway {

    private final ObjectProvider<JavaMailSender> sender;
    private final MailSettings settings;
    private final MailFolder folder;

    public SmtpMailGateway(ObjectProvider<JavaMailSender> sender, MailSettings settings, MailFolder folder) {
        this.sender = sender;
        this.settings = settings;
        this.folder = folder;
    }

    @Override
    public void send(String to, String subject, String body) {
        if (folder.on()) {
            folder.save(settings.from(), to, subject, body);
            return;
        }
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null) {
            throw new IllegalStateException("No mail server is set up (spring.mail.host)");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(settings.from());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mail.send(message);
    }
}
