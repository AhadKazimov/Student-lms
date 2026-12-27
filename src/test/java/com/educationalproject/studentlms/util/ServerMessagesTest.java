package com.educationalproject.studentlms.util;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ServerMessagesTest {

    @Test
    void picksTheLanguageFromAcceptLanguage() {
        assertThat(ServerMessages.language((String) null)).isEqualTo("en");
        assertThat(ServerMessages.language("ru")).isEqualTo("ru");
        assertThat(ServerMessages.language("az-Latn-AZ,az;q=0.9,en;q=0.8")).isEqualTo("az");
        assertThat(ServerMessages.language("de-DE,ru;q=0.5")).isEqualTo("ru");
        assertThat(ServerMessages.language("fr")).isEqualTo("en");
    }

    @Test
    void translatesAMessageAndKeepsItsValues() {
        assertThat(ServerMessages.translate("Course not found: 42", "ru")).isEqualTo("Курс не найден: 42");
        assertThat(ServerMessages.translate("Course not found: 42", "az")).isEqualTo("Kurs tapılmadı: 42");
        assertThat(ServerMessages.translate("Course not found: 42", "en")).isEqualTo("Course not found: 42");
    }

    @Test
    void leavesUnknownMessagesInEnglish() {
        assertThat(ServerMessages.translate("Something nobody wrote down", "ru")).isEqualTo("Something nobody wrote down");
        assertThat(ServerMessages.translate(null, "ru")).isNull();
    }

    @Test
    void translatesKnownWordsInsideAMessage() {
        assertThat(ServerMessages.translate("You can only edit your own messages", "ru"))
                .isEqualTo("Можно изменять только свои сообщения");
        assertThat(ServerMessages.translate("Ali Valiyev is already a teacher", "az"))
                .isEqualTo("Ali Valiyev artıq müəllimdir");
        assertThat(ServerMessages.translate("Section A has enrollments, feedback; it cannot be deleted. Set its status to CANCELLED instead", "ru"))
                .isEqualTo("У группы A есть: записи студентов, отзывы; её нельзя удалить. Вместо этого установите статус «Отменена»");
    }

    @Test
    void picksTheMostSpecificTemplate() {
        assertThat(ServerMessages.translate("email is required.", "ru")).isEqualTo("Нужно указать: эл. почта.");
        assertThat(ServerMessages.translate("title is required", "ru")).isEqualTo("Нужно указать: Название");
        assertThat(ServerMessages.translate("1 piece of handed-in work is not graded yet: HW1 (Ali Valiyev)", "az"))
                .isEqualTo("Təhvil verilmiş 1 iş hələ qiymətləndirilməyib: HW1 (Ali Valiyev)");
    }

    @Test
    void translatesAMessageInsideAnother() {
        assertThat(ServerMessages.translate("Row 3: Unknown semester \"Fall 2030\". Nothing was imported; check the file again.", "ru"))
                .isEqualTo("Строка 3: Не найдено (семестр): «Fall 2030». Ничего не импортировано; проверьте файл ещё раз.");
        // The import adds a full stop to messages that had none.
        assertThat(ServerMessages.translate("Course not found: 42.", "az")).isEqualTo("Kurs tapılmadı: 42.");
    }

    @Test
    void aSectionIsNamedInTheLanguageOfTheMessage() {
        String dropped = "Ali Aliyev dropped PHIL 110 Logic, Part 2, section K. Their work, grades and attendance so far are kept.";
        assertThat(ServerMessages.translate(dropped, "az")).startsWith("Ali Aliyev PHIL 110 Logic, Part 2 (K qrupu) kursundan çıxdı.");
        assertThat(ServerMessages.translate("Final grades: CS101 Programming, section CS101-A", "ru"))
                .endsWith(": CS101 Programming (группа CS101-A)");
        assertThat(ServerMessages.translate(dropped, "en")).isEqualTo(dropped);
    }

    @Test
    void everyMessageHasBothTranslationsWithTheSamePlaceholders() throws Exception {
        JsonNode root;
        try (InputStream in = getClass().getResourceAsStream("/i18n/server-messages.json")) {
            root = JsonMapper.builder().build().readTree(in);
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode m : root.get("messages")) {
            String en = m.get("en").asString();
            assertThat(seen.add(en)).as("twice: %s", en).isTrue();
            for (String lang : List.of("az", "ru")) {
                assertThat(m.has(lang)).as("%s has no %s", en, lang).isTrue();
                assertThat(holes(m.get(lang).asString())).as("%s in %s", en, lang).isEqualTo(holes(en));
            }
            // Each message is found again when its values are filled in.
            String sample = en.replaceAll("\\{\\d+}", "Zz9");
            assertThat(ServerMessages.translate(sample, "ru")).as(en).isNotEqualTo(sample);
        }
    }

    private static List<String> holes(String text) {
        List<String> holes = new ArrayList<>();
        Matcher m = Pattern.compile("\\{\\d+}").matcher(text);
        while (m.find()) {
            holes.add(m.group());
        }
        holes.sort(null);
        return holes;
    }
}
