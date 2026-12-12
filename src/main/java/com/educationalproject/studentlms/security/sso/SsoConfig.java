package com.educationalproject.studentlms.security.sso;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

/**
 * The university's Entra ID as an OpenID Connect provider, only when app.sso.enabled=true. The addresses are
 * written out instead of discovered, so the app starts without reaching Microsoft. The issuer is the
 * university's own tenant, so ID tokens from any other tenant fail Spring Security's checks.
 */
@Configuration
public class SsoConfig {

    @Bean
    @ConditionalOnProperty(name = "app.sso.enabled", havingValue = "true")
    public ClientRegistrationRepository microsoftRegistration(SsoSettings s) {
        String base = "https://login.microsoftonline.com/" + s.tenantId();
        ClientRegistration microsoft = ClientRegistration.withRegistrationId(SsoSettings.REGISTRATION_ID)
                .clientName("Microsoft")
                .clientId(s.clientId())
                .clientSecret(s.clientSecret())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri(base + "/oauth2/v2.0/authorize")
                .tokenUri(base + "/oauth2/v2.0/token")
                .jwkSetUri(base + "/discovery/v2.0/keys")
                .issuerUri(s.issuer())
                .userNameAttributeName("sub")
                .build();
        return new InMemoryClientRegistrationRepository(microsoft);
    }
}
