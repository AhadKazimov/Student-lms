package com.educationalproject.studentlms;

import com.educationalproject.studentlms.config.FrontendConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The web app is served by Spring: real files as they are, app screens as index.html (so a page reload works),
 * while the API keeps its own rules. Uses the small index.html in src/test/resources/static.
 * Starts the whole app, so it needs MySQL like the other full-app tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FrontendServingTest {

    @Autowired MockMvc mvc;

    @Test
    void homePageIsTheAppWithoutLogin() throws Exception {
        // Spring Boot's welcome page forwards "/" to index.html; a real server follows that, MockMvc does not.
        var result = mvc.perform(get("/")).andExpect(status().isOk()).andReturn();
        String forwarded = result.getResponse().getForwardedUrl();
        String body = forwarded == null ? result.getResponse().getContentAsString()
                : mvc.perform(get("/" + forwarded.replaceFirst("^/", ""))).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("frontend-test-page");
    }

    @Test
    void reloadingAScreenGivesTheApp() throws Exception {
        for (String path : new String[] {"/courses/1", "/timetable", "/messages/4", "/login"}) {
            mvc.perform(get(path).accept(MediaType.TEXT_HTML))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string(containsString("frontend-test-page")));
        }
    }

    @Test
    void realFilesAreServedAsThemselves() throws Exception {
        mvc.perform(get("/assets/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("frontend-test-asset")));
    }

    @Test
    void missingFileIs404NotTheApp() throws Exception {
        mvc.perform(get("/assets/missing.js"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("frontend-test-page"))));
    }

    @Test
    void apiStillNeedsALogin() throws Exception {
        mvc.perform(get("/api/student/schedule")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/no-such-endpoint")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyReadingIsPublicOutsideTheApi() throws Exception {
        mvc.perform(post("/courses/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void apiDocsAreNotReplacedByTheApp() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Student LMS API")));
    }

    @Test
    void decidesWhichPathsAreAppScreens() {
        assertThat(FrontendConfig.isAppRoute("courses/1")).isTrue();
        assertThat(FrontendConfig.isAppRoute("")).isTrue();
        assertThat(FrontendConfig.isAppRoute("api/student/x")).isFalse();
        assertThat(FrontendConfig.isAppRoute("api")).isFalse();
        assertThat(FrontendConfig.isAppRoute("v3/api-docs")).isFalse();
        assertThat(FrontendConfig.isAppRoute("swagger-ui/index.html")).isFalse();
        assertThat(FrontendConfig.isAppRoute("assets/x.js")).isFalse();
        assertThat(FrontendConfig.isAppRoute("favicon.svg")).isFalse();
    }

}
