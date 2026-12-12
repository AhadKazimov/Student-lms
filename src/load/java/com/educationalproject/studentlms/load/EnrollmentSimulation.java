package com.educationalproject.studentlms.load;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.details;
import static io.gatling.javaapi.core.CoreDsl.forAll;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static io.gatling.javaapi.core.CoreDsl.rampUsers;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * The start of a term: every student logs in and tries to enroll in three sections, all within a minute, with
 * many going for the same few popular sections. Run by scripts/load-test.ps1 against the scratch database
 * lms_load (never the real one), which load-test/seed.sql fills.
 *
 * Passes only if every enrollment answers 200 (enrolled) or 409 "This course section is full", nothing else
 * fails, and 95% of enrollment requests answer within half a second. Logins are measured on their own.
 * The script then checks the data: no section over capacity and nobody enrolled twice.
 */
public class EnrollmentSimulation extends Simulation {

    static final String PASSWORD = "LoadTest-Password-1";
    static final String FULL = "This course section is full";

    final String baseUrl = System.getProperty("lms.url", "http://localhost:8081");
    final int students = Integer.getInteger("lms.students", 2000);
    final int firstSection = Integer.getInteger("lms.firstSection", 1);
    final int sections = Integer.getInteger("lms.sections", 40);
    final int popular = Integer.getInteger("lms.popular", 5);
    final int seconds = Integer.getInteger("lms.seconds", 60);

    /** Student i, with three different sections; each pick is one of the popular ones 60% of the time. */
    Iterator<Map<String, Object>> feeder() {
        Random random = new Random(42);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 1; i <= students; i++) {
            List<Integer> picks = new ArrayList<>();
            while (picks.size() < 3) {
                int s = random.nextDouble() < 0.6 ? random.nextInt(popular) : random.nextInt(sections);
                int id = firstSection + s;
                if (!picks.contains(id)) {
                    picks.add(id);
                }
            }
            Map<String, Object> row = new HashMap<>();
            row.put("email", String.format("load%04d@load.invalid", i));
            row.put("sections", picks);
            rows.add(row);
        }
        Collections.shuffle(rows, random);
        return rows.iterator();
    }

    final HttpProtocolBuilder protocol = http.baseUrl(baseUrl)
            .acceptHeader("application/json")
            .contentTypeHeader("application/json")
            .shareConnections();

    final ScenarioBuilder term = scenario("Start of term")
            .feed(feeder())
            .exec(http("login").post("/api/auth/login")
                    .body(StringBody("{\"email\":\"#{email}\",\"password\":\"" + PASSWORD + "\"}"))
                    .check(status().is(200), jsonPath("$.token").saveAs("token")))
            .foreach("#{sections}", "sectionId").on(
                    exec(http("enroll").post("/api/student/enroll")
                            .header("Authorization", "Bearer #{token}")
                            .body(StringBody("{\"courseSectionId\":#{sectionId}}"))
                            .check(status().in(200, 409))
                            .checkIf((response, session) -> response.status().code() == 409)
                            .then(jsonPath("$.error").is(FULL))));

    {
        setUp(term.injectOpen(rampUsers(students).during(Duration.ofSeconds(seconds))))
                .protocols(protocol)
                .assertions(
                        forAll().failedRequests().count().is(0L),
                        details("enroll").responseTime().percentile(95).lt(500));
    }

    private static io.gatling.javaapi.core.ChainBuilder exec(io.gatling.javaapi.http.HttpRequestActionBuilder request) {
        return io.gatling.javaapi.core.CoreDsl.exec(request);
    }
}
