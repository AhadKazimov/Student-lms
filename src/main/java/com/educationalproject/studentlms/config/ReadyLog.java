package com.educationalproject.studentlms.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Says when the app is really ready. The port opens, and "Started ..." is logged, before the admin account and the
 * sample data are loaded; this line comes after both, so scripts that check the app (the Docker job on GitHub)
 * wait for it.
 */
@Component
public class ReadyLog {

    private static final Logger log = LoggerFactory.getLogger(ReadyLog.class);

    @EventListener(ApplicationReadyEvent.class)
    public void ready() {
        log.info("Student LMS is ready.");
    }
}
