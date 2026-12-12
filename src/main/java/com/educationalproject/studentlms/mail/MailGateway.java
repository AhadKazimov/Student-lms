package com.educationalproject.studentlms.mail;

/** Hands one plain-text email to the mail server. Throws if it cannot. (Replaced by a fake in tests.) */
public interface MailGateway {
    void send(String to, String subject, String body);
}
