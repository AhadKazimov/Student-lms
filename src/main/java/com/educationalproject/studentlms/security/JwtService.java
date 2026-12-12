package com.educationalproject.studentlms.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.function.Function;

@Service
public class JwtService {

    private final String secret;
    private final long expirationMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this.secret = secret;
        this.expirationMs = expirationMs;
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    /** Claim holding the account's password-change time (epoch seconds) when the token was issued. */
    static final String PASSWORD_CHANGED_CLAIM = "pwc";

    public String generateToken(String email, String role) {
        return generateToken(email, role, null);
    }

    /**
     * A token tied to the account's current password: once the password changes again (or an admin issues a
     * code), passwordChangedAt no longer matches and the token is refused, however close in time.
     */
    public String generateToken(String email, String role, java.time.LocalDateTime passwordChangedAt) {
        return Jwts.builder()
                .subject(email)
                .claim("role", role)
                .claim(PASSWORD_CHANGED_CLAIM, passwordChangedAt == null ? null : epochSeconds(passwordChangedAt))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /** The password-change time the token was issued under (epoch seconds), or null for none. */
    public Long extractPasswordChangedAt(String token) {
        return extractClaim(token, claims -> claims.get(PASSWORD_CHANGED_CLAIM, Long.class));
    }

    public static long epochSeconds(java.time.LocalDateTime t) {
        return t.atZone(java.time.ZoneId.systemDefault()).toEpochSecond();
    }

    public String extractRole(String token) {
        return extractClaim(token, claims -> claims.get("role", String.class));
    }

    public boolean isTokenValid(String token, String expectedEmail) {
        String email = extractEmail(token);
        return email.equals(expectedEmail) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private <T> T extractClaim(String token, Function<Claims, T> resolver) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return resolver.apply(claims);
    }
}