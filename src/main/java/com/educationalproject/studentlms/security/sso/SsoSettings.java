package com.educationalproject.studentlms.security.sso;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** app.sso.* (see application.properties). */
@Component
public class SsoSettings {

    public static final String REGISTRATION_ID = "microsoft";

    private final boolean enabled;
    private final String tenantId;
    private final String clientId;
    private final String clientSecret;
    private final boolean passwordsForAdminsOnly;

    public SsoSettings(@Value("${app.sso.enabled:false}") boolean enabled,
                       @Value("${app.sso.tenant-id:}") String tenantId,
                       @Value("${app.sso.client-id:}") String clientId,
                       @Value("${app.sso.client-secret:}") String clientSecret,
                       @Value("${app.sso.password-login:everyone}") String passwordLogin) {
        String who = passwordLogin.strip().toLowerCase(Locale.ROOT);
        if (!who.equals("everyone") && !who.equals("admins")) {
            throw new IllegalStateException("app.sso.password-login must be everyone or admins, not " + passwordLogin);
        }
        if (enabled && (tenantId.isBlank() || clientId.isBlank() || clientSecret.isBlank())) {
            throw new IllegalStateException(
                    "app.sso.enabled=true needs app.sso.tenant-id, app.sso.client-id and app.sso.client-secret");
        }
        this.enabled = enabled;
        this.tenantId = tenantId.strip();
        this.clientId = clientId.strip();
        this.clientSecret = clientSecret.strip();
        // Without Microsoft sign-in, nobody could log in at all: passwords stay on for everyone.
        this.passwordsForAdminsOnly = enabled && who.equals("admins");
    }

    public boolean enabled() {
        return enabled;
    }

    public String tenantId() {
        return tenantId;
    }

    public String clientId() {
        return clientId;
    }

    public String clientSecret() {
        return clientSecret;
    }

    /** Students and teachers must use Microsoft; admins keep their password as a way in. */
    public boolean passwordsForAdminsOnly() {
        return passwordsForAdminsOnly;
    }

    /** The issuer of this tenant's tokens; tokens from any other tenant are refused. */
    public String issuer() {
        return "https://login.microsoftonline.com/" + tenantId + "/v2.0";
    }
}
