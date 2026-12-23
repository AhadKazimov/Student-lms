package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.BlockedWord;
import com.educationalproject.studentlms.repository.BlockedWordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Refuses messages containing a blocked word or phrase (the list admins edit on the Messages page).
 *
 * Matching is by whole words, so "class" never matches "ass". A trailing * matches any word starting with it.
 * It also sees through the usual disguises: letter case, accents, digits or symbols standing in for letters
 * ("sh1t", "@sshole"), stretched letters ("fuuuck") and letters spaced out ("f u c k", "f.u.c.k").
 */
@Service
public class MessageFilter {

    private final BlockedWordRepository words;
    private volatile List<Pattern> patterns;

    public MessageFilter(BlockedWordRepository words) {
        this.words = words;
    }

    /** Throws if the text contains a blocked word or phrase. */
    public void check(String text) {
        find(text).ifPresent(w -> {
            throw new IllegalArgumentException("Your message contains language that is not allowed in the LMS (\""
                    + w + "\"). Please rephrase it.");
        });
    }

    /** The first blocked entry the text contains, as the admin wrote it without its *. */
    public Optional<String> find(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        List<String> tokens = tokens(text);
        List<List<String>> readings = List.of(tokens, joinSpacedLetters(tokens));
        for (Pattern p : patterns()) {
            for (List<String> reading : readings) {
                if (p.matches(reading)) {
                    return Optional.of(p.shown);
                }
            }
        }
        return Optional.empty();
    }

    /** Call after the list changes. Again once the change is committed: a message checked meanwhile read the old list. */
    public void reload() {
        patterns = null;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    patterns = null;
                }
            });
        }
    }

    /** The form a list entry is stored in: trimmed, lower case, single spaces. Empty if nothing is left. */
    public static String normalizeEntry(String word) {
        if (word == null) {
            return "";
        }
        return word.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private List<Pattern> patterns() {
        List<Pattern> p = patterns;
        if (p == null) {
            p = new ArrayList<>();
            for (BlockedWord w : words.findAll()) {
                Pattern pattern = Pattern.of(w.getWord());
                if (pattern != null) {
                    p.add(pattern);
                }
            }
            patterns = p;
        }
        return p;
    }

    /** Lower case, accents dropped, look-alike digits and symbols read as letters, split into words. */
    static List<String> tokens(String text) {
        String s = Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = lookAlike(s.charAt(i));
            if (Character.isLetter(c)) {
                word.append(c);
            } else if (!word.isEmpty()) {
                out.add(word.toString());
                word.setLength(0);
            }
        }
        if (!word.isEmpty()) {
            out.add(word.toString());
        }
        return out;
    }

    private static char lookAlike(char c) {
        return switch (c) {
            case '0' -> 'o';
            case '1' -> 'i';
            case '3' -> 'e';
            case '4', '@' -> 'a';
            case '5', '$' -> 's';
            case '7' -> 't';
            default -> c;
        };
    }

    /**
     * Whether the word is the entry with any of its letters stretched: "fuuuck" is "fuck", but "as" is not "ass".
     * With prefix, the word may go on after it.
     */
    static boolean matches(String word, String entry, boolean prefix) {
        int w = 0;
        int e = 0;
        while (e < entry.length()) {
            int needed = run(entry, e);
            if (w >= word.length() || word.charAt(w) != entry.charAt(e) || run(word, w) < needed) {
                return false;
            }
            w += run(word, w);
            e += needed;
        }
        return prefix || w == word.length();
    }

    /** How many times the letter at this place repeats from here on. */
    private static int run(String s, int from) {
        int to = from;
        while (to < s.length() && s.charAt(to) == s.charAt(from)) {
            to++;
        }
        return to - from;
    }

    /** Runs of three or more single letters read as one word: "f u c k" is "fuck". */
    private static List<String> joinSpacedLetters(List<String> tokens) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < tokens.size()) {
            int j = i;
            while (j < tokens.size() && run(tokens.get(j), 0) == tokens.get(j).length()) {
                j++;
            }
            if (j - i >= 3) {
                out.add(String.join("", tokens.subList(i, j)));
                i = j;
            } else {
                out.add(tokens.get(i));
                i++;
            }
        }
        return out;
    }

    /** One list entry: its words, and whether the last one is a prefix (entry ended in *). */
    private record Pattern(List<String> parts, boolean prefix, String shown) {

        static Pattern of(String entry) {
            String e = normalizeEntry(entry);
            boolean prefix = e.endsWith("*");
            String bare = prefix ? e.substring(0, e.length() - 1).strip() : e;
            List<String> parts = tokens(bare);
            return parts.isEmpty() ? null : new Pattern(parts, prefix, bare);
        }

        boolean matches(List<String> words) {
            int n = parts.size();
            for (int start = 0; start + n <= words.size(); start++) {
                boolean all = true;
                for (int k = 0; k < n && all; k++) {
                    String word = words.get(start + k);
                    String part = parts.get(k);
                    boolean last = k == n - 1;
                    all = MessageFilter.matches(word, part, last && prefix);
                }
                if (all) {
                    return true;
                }
            }
            return false;
        }
    }
}
