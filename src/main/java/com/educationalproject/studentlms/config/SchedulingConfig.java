package com.educationalproject.studentlms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Background jobs: sending the email outbox and the "due soon" reminders (see the mail package). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
