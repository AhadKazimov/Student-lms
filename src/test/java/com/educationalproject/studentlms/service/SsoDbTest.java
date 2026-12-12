package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.AuditEntry;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AuditEntryRepository;
import com.educationalproject.studentlms.security.sso.SsoService;
import com.educationalproject.studentlms.security.sso.SsoService.Outcome;
import com.educationalproject.studentlms.security.sso.SsoService.Refusal;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Signing in with Microsoft, against the configured MySQL in a rolled-back transaction. Microsoft itself is
 * simulated: signIn gets the claims Spring Security would have checked and passed on (tid, oid, email). With
 * password login kept for admins only.
 */
@SpringBootTest(properties = {"app.sso.enabled=true", "app.sso.tenant-id=tenant-uni", "app.sso.client-id=lms-client",
        "app.sso.client-secret=not-a-real-secret", "app.sso.password-login=admins"})
@AutoConfigureMockMvc
@Transactional
class SsoDbTest {

    static final String PASSWORD = "Correct-Horse-91";

    @Autowired SsoService sso;
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired AuditEntryRepository auditRows;
    @Autowired PasswordEncoder encoder;

    DbFixture f;
    User ali;
    User admin;
    String oid;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ali = f.student("Aliyev").getUser();
        ali.setPasswordHash(encoder.encode(PASSWORD));
        admin = f.user("Admin", User.Role.ADMIN);
        admin.setPasswordHash(encoder.encode(PASSWORD));
        oid = UUID.randomUUID().toString();
        em.flush();
    }

    private static Map<String, Object> claims(String tid, String oid, String email) {
        Map<String, Object> c = new HashMap<>();
        c.put("tid", tid);
        c.put("oid", oid);
        if (email != null) c.put("email", email);
        return c;
    }

    private User reload(User u) {
        em.flush();
        em.clear();
        return em.find(User.class, u.getId());
    }

    @Test
    void theFirstSignInMatchesByEmailAndLaterOnesByMicrosoftsId() {
        long before = auditRows.count();
        Outcome first = sso.signIn(claims("tenant-uni", oid, ali.getEmail().toUpperCase()));
        assertThat(first.userId()).isEqualTo(ali.getId());
        assertThat(reload(ali).getExternalId()).isEqualTo(oid);
        assertThat(auditRows.count()).isEqualTo(before + 1);
        AuditEntry linked = auditRows.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0);
        assertThat(linked.getAction()).isEqualTo("SSO_LOGIN_LINKED");
        assertThat(linked.getSubjectUserId()).isEqualTo(ali.getId());
        assertThat(linked.getActorUserId()).isEqualTo(ali.getId());

        // Later: the same person, even with another email at Microsoft; nothing more is logged.
        assertThat(sso.signIn(claims("tenant-uni", oid, "renamed@uni.edu")).userId()).isEqualTo(ali.getId());
        assertThat(auditRows.count()).isEqualTo(before + 1);
    }

    @Test
    void preferredUsernameIsUsedWhenThereIsNoEmailClaim() {
        Map<String, Object> c = claims("tenant-uni", oid, null);
        c.put("preferred_username", ali.getEmail());
        assertThat(sso.signIn(c).userId()).isEqualTo(ali.getId());
        assertThat(sso.signIn(claims("tenant-uni", UUID.randomUUID().toString(), null)).refusal()).isEqualTo(Refusal.INCOMPLETE);
    }

    @Test
    void onlyExistingActiveAccountsOfTheUniversitysTenantGetIn() {
        assertThat(sso.signIn(claims("another-tenant", oid, ali.getEmail())).refusal()).isEqualTo(Refusal.OTHER_TENANT);
        assertThat(sso.signIn(claims(null, oid, ali.getEmail())).refusal()).isEqualTo(Refusal.OTHER_TENANT);
        assertThat(sso.signIn(claims("tenant-uni", oid, f.email("nobody"))).refusal()).isEqualTo(Refusal.NO_ACCOUNT);
        assertThat(sso.signIn(claims("tenant-uni", null, ali.getEmail())).refusal()).isEqualTo(Refusal.INCOMPLETE);
        assertThat(reload(ali).getExternalId()).as("nothing was linked").isNull();

        User inactive = reload(ali);
        inactive.setIsActive(false);
        em.flush();
        assertThat(sso.signIn(claims("tenant-uni", oid, inactive.getEmail())).refusal()).isEqualTo(Refusal.DEACTIVATED);
        assertThat(reload(inactive).getExternalId()).isNull();
    }

    @Test
    void anAccountLinkedToAnotherMicrosoftAccountIsRefusedAndALinkedDeactivatedOneToo() {
        sso.signIn(claims("tenant-uni", oid, ali.getEmail()));
        assertThat(sso.signIn(claims("tenant-uni", "someone-else", ali.getEmail())).refusal())
                .isEqualTo(Refusal.LINKED_ELSEWHERE);
        User linked = reload(ali);
        linked.setIsActive(false);
        em.flush();
        assertThat(sso.signIn(claims("tenant-uni", oid, ali.getEmail())).refusal()).isEqualTo(Refusal.DEACTIVATED);
    }

    @Test
    void aStudentWaitingToChooseAPasswordNoLongerHasToButAnAdminStillDoes() {
        ali.setMustChangePassword(true);
        admin.setMustChangePassword(true);
        em.flush();
        sso.signIn(claims("tenant-uni", oid, ali.getEmail()));
        sso.signIn(claims("tenant-uni", UUID.randomUUID().toString(), admin.getEmail()));
        assertThat(reload(ali).isMustChangePassword()).isFalse();
        assertThat(reload(admin).isMustChangePassword()).isTrue();
    }

    // ---------- over HTTP ----------

    @Test
    void theButtonIsOfferedAndStartsAtMicrosoftForTheUniversitysTenant() throws Exception {
        mvc.perform(get("/api/auth/sso")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.passwordsForAdminsOnly").value(true));

        String location = mvc.perform(get("/oauth2/authorization/microsoft"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith("https://login.microsoftonline.com/tenant-uni/oauth2/v2.0/authorize?")
                .contains("client_id=lms-client")
                .contains("scope=openid%20profile%20email")
                .contains("redirect_uri=http://localhost/login/oauth2/code/microsoft")
                .contains("state=").contains("nonce=");
    }

    @Test
    void aReturnFromMicrosoftThatWasNotStartedHereIsRefused() throws Exception {
        mvc.perform(get("/login/oauth2/code/microsoft?code=forged&state=forged"))
                .andExpect(status().is3xxRedirection())
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/login?sso=failed"));
    }

    @Test
    void theExchangeCodeGivesATokenOnce() throws Exception {
        String code = sso.exchangeCodeFor(sso.signIn(claims("tenant-uni", oid, ali.getEmail())).userId());
        String reply = mvc.perform(post("/api/auth/sso/exchange").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ali.getEmail()))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(reply, "$.token");
        mvc.perform(get("/api/account/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        mvc.perform(post("/api/auth/sso/exchange").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This sign-in link has expired or was already used. Sign in again."));
        mvc.perform(post("/api/auth/sso/exchange").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void withPasswordsForAdminsOnlyAStudentsRightPasswordIsRefusedButTheAdminsWorks() throws Exception {
        String ip = "10.88." + (f.tag.hashCode() & 0xff) + ".1";
        mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ali.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Password login is turned off for your account: use Sign in with Microsoft"));
        // A wrong password still gets the usual answer, so this reveals nothing more.
        mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ali.getEmail() + "\",\"password\":\"wrong-one-12\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + admin.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }
}
