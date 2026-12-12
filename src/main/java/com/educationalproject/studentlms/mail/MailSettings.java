package com.educationalproject.studentlms.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** app.mail.* (see application.properties). */
@Component
public class MailSettings {

    private final boolean enabled;
    private final String from;
    private final String baseUrl;

    public MailSettings(@Value("${app.mail.enabled:false}") boolean enabled,
                        @Value("${app.mail.from:Student LMS <no-reply@localhost>}") String from,
                        @Value("${app.mail.base-url:http://localhost:5173}") String baseUrl) {
        this.enabled = enabled;
        this.from = from;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Off: nothing is queued and nothing is sent. */
    public boolean enabled() {
        return enabled;
    }

    public String from() {
        return from;
    }

    /** A link into the web app, e.g. link("/transcript"). */
    public String link(String path) {
        return baseUrl + path;
    }
}
