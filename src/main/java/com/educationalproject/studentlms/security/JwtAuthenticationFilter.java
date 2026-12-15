package com.educationalproject.studentlms.security;

import com.educationalproject.studentlms.util.ServerMessages;
import com.educationalproject.studentlms.entity.User;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String CHANGE_FIRST = "Change your password first";

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        // A bad, forged or expired token, one for a deleted or deactivated user, or one issued before the
        // password last changed, leaves the request unauthenticated. Protected endpoints then answer 401.
        try {
            String email = jwtService.extractEmail(token);

            if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                User user = userDetailsService.loadUser(email);
                UserDetails userDetails = CustomUserDetailsService.toDetails(user);

                if (userDetails.isEnabled() && jwtService.isTokenValid(token, email)
                        && !issuedBeforePasswordChange(token, user)) {
                    if (user.isMustChangePassword() && !allowedBeforePasswordChange(request)) {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        response.setCharacterEncoding("UTF-8");
                        response.getWriter().write("{\"error\":\"" + ServerMessages.translate(CHANGE_FIRST, request) + "\"}");
                        return;
                    }
                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Changing a password (or an admin issuing a code) ends sessions that started before it: a token is only
     * good for the password-change time it was issued under. An exact match, so timing cannot slip through.
     */
    private boolean issuedBeforePasswordChange(String token, User user) {
        Long expected = user.getPasswordChangedAt() == null ? null : JwtService.epochSeconds(user.getPasswordChangedAt());
        return !java.util.Objects.equals(jwtService.extractPasswordChangedAt(token), expected);
    }

    /** With mustChangePassword set, only these calls work: who am I, and changing the password. */
    private static boolean allowedBeforePasswordChange(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return !path.startsWith("/api/")
                || ("GET".equals(method) && path.equals("/api/account/me"))
                || ("POST".equals(method) && path.equals("/api/account/password"))
                || ("PUT".equals(method) && path.equals("/api/account/language"));
    }
}