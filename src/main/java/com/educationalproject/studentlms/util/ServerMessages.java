package com.educationalproject.studentlms.util;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's messages in the language the browser asks for (Accept-Language: en, az or ru). The services keep
 * writing English; a message on its way out is matched against the English templates in
 * i18n/server-messages.json ("Course not found: {0}") and sent in the other language with its values filled in.
 * A message with no template goes out in English.
 */
public final class ServerMessages {

    public static final List<String> LANGUAGES = List.of("en", "az", "ru");

    private record Template(Pattern english, List<Integer> holes, Map<String, String> texts, int literalLength) {
    }

    private static final List<Template> TEMPLATES = new ArrayList<>();
    /** English value → its translation per language, e.g. "edit" → {az: "redaktə edə", ru: "изменять"}. */
    private static final Map<String, Map<String, String>> WORDS = new HashMap<>();
    private static final Pattern HOLE = Pattern.compile("\\{(\\d+)}");

    static {
        try (InputStream in = ServerMessages.class.getResourceAsStream("/i18n/server-messages.json")) {
            if (in == null) {
                throw new IllegalStateException("i18n/server-messages.json is missing");
            }
            JsonNode root = JsonMapper.builder().build().readTree(in);
            for (JsonNode m : root.get("messages")) {
                TEMPLATES.add(compile(m.get("en").asString(), texts(m)));
            }
            // The most specific first: "{0} is required." before "{0} is required".
            TEMPLATES.sort(Comparator.comparingInt(Template::literalLength).reversed());
            for (JsonNode w : root.get("words")) {
                WORDS.put(w.get("en").asString(), texts(w));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ServerMessages() {
    }

    private static Map<String, String> texts(JsonNode node) {
        Map<String, String> texts = new HashMap<>();
        for (String lang : LANGUAGES) {
            if (node.has(lang)) {
                texts.put(lang, node.get(lang).asString());
            }
        }
        return texts;
    }

    private static Template compile(String english, Map<String, String> texts) {
        StringBuilder regex = new StringBuilder();
        List<Integer> holes = new ArrayList<>();
        Matcher m = HOLE.matcher(english);
        int last = 0;
        int literal = 0;
        while (m.find()) {
            regex.append(Pattern.quote(english.substring(last, m.start()))).append("(.+?)");
            literal += m.start() - last;
            holes.add(Integer.parseInt(m.group(1)));
            last = m.end();
        }
        regex.append(Pattern.quote(english.substring(last)));
        literal += english.length() - last;
        return new Template(Pattern.compile(regex.toString(), Pattern.DOTALL), holes, texts, literal);
    }

    /** The first of en, az and ru that the request's Accept-Language names; English otherwise. */
    public static String language(HttpServletRequest request) {
        return request == null ? "en" : language(request.getHeader("Accept-Language"));
    }

    public static String language(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return "en";
        }
        for (String part : acceptLanguage.split(",")) {
            String tag = part.split(";")[0].trim().toLowerCase(Locale.ROOT);
            String lang = tag.length() >= 2 ? tag.substring(0, 2) : tag;
            if (LANGUAGES.contains(lang)) {
                return lang;
            }
        }
        return "en";
    }

    public static String translate(String message, HttpServletRequest request) {
        return translate(message, language(request));
    }

    /** The message in this language, or as it is when the language is English or no template matches it. */
    public static String translate(String message, String lang) {
        if (message == null || "en".equals(lang) || !LANGUAGES.contains(lang)) {
            return message;
        }
        String found = match(message, lang, 0);
        if (found != null) {
            return found;
        }
        // The import adds a full stop to messages that had none.
        if (message.endsWith(".")) {
            String withoutStop = match(message.substring(0, message.length() - 1), lang, 0);
            if (withoutStop != null) {
                return withoutStop.endsWith(".") ? withoutStop : withoutStop + ".";
            }
        }
        return message;
    }

    private static String match(String message, String lang, int depth) {
        for (Template t : TEMPLATES) {
            String text = t.texts().get(lang);
            if (text == null) {
                continue;
            }
            Matcher m = t.english().matcher(message);
            if (!m.matches()) {
                continue;
            }
            String out = text;
            for (int i = 0; i < t.holes().size(); i++) {
                String value = value(m.group(i + 1), lang, depth);
                out = out.replace("{" + t.holes().get(i) + "}", value);
            }
            return out;
        }
        return null;
    }

    /** A date and time as emails write it in English: "20 Dec 2026, 23:59". */
    private static final DateTimeFormatter ENGLISH_WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final Pattern WHEN = Pattern.compile("\\d{1,2} [A-Z][a-z]{2} \\d{4}, \\d{2}:\\d{2}");

    /** A section as GradeSubmissionService.courseName writes it: "CS101 Programming, section A". */
    private static final Pattern SECTION = Pattern.compile("(.+), section (\\S+)");
    /** In brackets, so the sentence around it can go on about the course ("... (A qrupu) kursundan çıxdı"). */
    private static final Map<String, String> SECTION_TEXTS = Map.of("az", "%s (%s qrupu)", "ru", "%s (группа %s)");

    /**
     * A known word, a list of known words, a date and time, a course section, a message of its own (as in "Row 3: …"), or the value
     * as it is.
     */
    private static String value(String value, String lang, int depth) {
        if (WHEN.matcher(value).matches()) {
            try {
                return LocalDateTime.parse(value, ENGLISH_WHEN)
                        .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag(lang)));
            } catch (DateTimeParseException e) {
                return value;
            }
        }
        Matcher section = SECTION.matcher(value);
        if (section.matches()) {
            return SECTION_TEXTS.get(lang).formatted(section.group(1), section.group(2));
        }
        String word = word(value, lang);
        if (word != null) {
            return word;
        }
        if (value.contains(", ")) {
            List<String> parts = new ArrayList<>();
            for (String part : value.split(", ")) {
                String w = word(part, lang);
                if (w == null) {
                    parts = null;
                    break;
                }
                parts.add(w);
            }
            if (parts != null) {
                return String.join(", ", parts);
            }
        }
        if (depth < 2 && value.length() > 12) {
            String inner = match(value, lang, depth + 1);
            if (inner == null && value.endsWith(".")) {
                inner = match(value.substring(0, value.length() - 1), lang, depth + 1);
                if (inner != null && !inner.endsWith(".")) {
                    inner += ".";
                }
            }
            if (inner != null) {
                return inner;
            }
        }
        return value;
    }

    private static String word(String value, String lang) {
        Map<String, String> texts = WORDS.get(value);
        return texts == null ? null : texts.get(lang);
    }
}
