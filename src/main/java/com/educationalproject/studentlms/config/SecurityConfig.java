package com.educationalproject.studentlms.config;

import com.educationalproject.studentlms.util.ServerMessages;
import com.educationalproject.studentlms.security.sso.SsoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import java.io.IOException;
import org.springframework.http.MediaType;
import jakarta.servlet.http.HttpServletResponse;
import com.educationalproject.studentlms.security.JwtAuthenticationFilter;
import com.educationalproject.studentlms.security.JwtService;
import com.educationalproject.studentlms.security.CustomUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public SecurityConfig(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.jwtAuthenticationFilter = new JwtAuthenticationFilter(jwtService, userDetailsService);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ObjectProvider<ClientRegistrationRepository> microsoft,
                                                   SsoService sso) throws Exception {
        ClientRegistrationRepository registrations = microsoft.getIfAvailable();
        if (registrations != null) {
            // Sign in with Microsoft: /oauth2/authorization/microsoft starts it, Microsoft returns to
            // /login/oauth2/code/microsoft. The web app then gets a single-use code, never the token itself.
            http.oauth2Login(o -> o
                    .loginPage("/login") // the web app's page; no generated Spring login page
                    .clientRegistrationRepository(registrations)
                    .successHandler((request, response, authentication) -> {
                        OidcUser person = (OidcUser) authentication.getPrincipal();
                        SsoService.Outcome outcome = sso.signIn(person.getClaims());
                        endSession(request);
                        response.sendRedirect(outcome.userId() != null
                                ? "/login/sso?code=" + sso.exchangeCodeFor(outcome.userId())
                                : "/login?sso=" + outcome.refusal().name().toLowerCase(java.util.Locale.ROOT));
                    })
                    .failureHandler((request, response, e) -> {
                        // Includes a token from another tenant, which fails the issuer check.
                        log.warn("Microsoft sign-in failed: {}", e.getMessage());
                        endSession(request);
                        response.sendRedirect("/login?sso=failed");
                    }));
        }
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/error").permitAll()
                        // API docs: they describe the endpoints, not data; every call still needs a token
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/students/register", "/api/teachers/register").hasAnyRole("ADMIN", "REGISTRAR")
                        // Whether email is on (and how much waits), so a registrar can offer to email login codes.
                        .requestMatchers(HttpMethod.GET, "/api/admin/email/counts").hasAnyRole("ADMIN", "REGISTRAR")
                        // Admin only: oversight (audit log, email, exam papers, message moderation, ratings),
                        // reopening submitted grades, roles, and the terms themselves.
                        .requestMatchers("/api/admin/audit/**", "/api/admin/email/**", "/api/admin/exams/**",
                                "/api/admin/messages/**", "/api/admin/course-sections/*/reopen-grades",
                                "/api/admin/enrollments/*/exam-retake/score",
                                "/api/admin/users/*/role", "/api/admin/teachers/*/feedback").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/academic-years/**", "/api/admin/semesters/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/admin/academic-years/**", "/api/admin/semesters/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/admin/academic-years/**", "/api/admin/semesters/**").hasRole("ADMIN")
                        // Everything else under /api/admin: the registrar's office work too (see README, Roles).
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "REGISTRAR")
                        .requestMatchers("/api/teacher/**").hasRole("TEACHER")
                        .requestMatchers("/api/student/**").hasRole("STUDENT")
                        .requestMatchers("/api/messages/**", "/api/account/**").authenticated()
                        // Every other API path needs a login too.
                        .requestMatchers("/api/**").authenticated()
                        // The web app itself (its pages, scripts and styles) is public: it holds no data,
                        // and every call it makes goes through the rules above.
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) ->
                                writeJsonError(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required"))
                        .accessDeniedHandler((request, response, e) ->
                                writeJsonError(request, response, HttpServletResponse.SC_FORBIDDEN, "Access denied"))
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The session only held the sign-in's state (state and nonce); the app itself stays stateless. */
    private static void endSession(jakarta.servlet.http.HttpServletRequest request) {
        jakarta.servlet.http.HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private static void writeJsonError(jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response,
                                       int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"" + ServerMessages.translate(message, request) + "\"}");
    }
}