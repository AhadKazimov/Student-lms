package com.educationalproject.studentlms.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * One-time login codes, e.g. "K7M2-QX9P-4TWA": 12 characters from an alphabet without look-alikes (no 0/O, 1/I/L),
 * about 60 bits of chance. Only a BCrypt hash is stored. Typing is forgiving: case, spaces and dashes are ignored.
 */
@Component
public class OneTimeCodes {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 12;

    private final SecureRandom random = new SecureRandom();
    private final PasswordEncoder passwordEncoder;

    public OneTimeCodes(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    /** A new code, grouped by four for reading out. */
    public String generate() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LENGTH; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public String hash(String code) {
        return passwordEncoder.encode(normalize(code));
    }

    public boolean matches(String typed, String hash) {
        return typed != null && hash != null && passwordEncoder.matches(normalize(typed), hash);
    }

    /** A hash no password can match: for accounts that only have a code, or whose password was replaced by one. */
    public String unusablePasswordHash() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return passwordEncoder.encode(java.util.HexFormat.of().formatHex(bytes));
    }

    static String normalize(String code) {
        return code.replaceAll("[\\s-]", "").toUpperCase();
    }
}
