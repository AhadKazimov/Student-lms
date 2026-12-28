package com.educationalproject.studentlms.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvTableTest {

    private static CsvTable read(String text) {
        return CsvTable.read(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readsCommaSeparatedRowsWithTheirSpreadsheetRowNumbers() {
        CsvTable t = read("firstName,lastName\r\nAli,Valiyev\r\nLeyla,Mammadova\r\n");

        assertThat(t.header()).containsExactly("firstName", "lastName");
        assertThat(t.rows()).hasSize(2);
        assertThat(t.rows().get(0).number()).isEqualTo(2);
        assertThat(t.rows().get(1).get("FIRSTNAME")).as("columns ignore case").isEqualTo("Leyla");
    }

    @Test
    void readsSemicolonsAsExcelSavesThemInSomeLanguages() {
        CsvTable t = read("courseCode;courseName;credits\nCS101;Intro, part 1;6\n");

        assertThat(t.rows().get(0).get("courseName")).isEqualTo("Intro, part 1");
        assertThat(t.rows().get(0).get("credits")).isEqualTo("6");
    }

    @Test
    void ignoresExcelsByteOrderMark() {
        CsvTable t = CsvTable.read(("﻿email\nali@uni.edu\n").getBytes(StandardCharsets.UTF_8));

        assertThat(t.header()).containsExactly("email");
        assertThat(t.rows().get(0).get("email")).isEqualTo("ali@uni.edu");
    }

    @Test
    void quotedFieldsMayHoldSeparatorsQuotesAndLineBreaks() {
        CsvTable t = read("code,description\nCS1,\"Lists, trees\nand \"\"graphs\"\"\"\nCS2,plain\n");

        assertThat(t.rows().get(0).get("description")).isEqualTo("Lists, trees\nand \"graphs\"");
        assertThat(t.rows().get(1).get("code")).isEqualTo("CS2");
    }

    @Test
    void skipsBlankLinesButKeepsRowNumbersAndReadsEmptyCellsAsMissing() {
        CsvTable t = read("a,b\n\n1, \n,,\n2,x\n");

        assertThat(t.rows()).extracting(CsvTable.Row::number).containsExactly(3L, 5L);
        assertThat(t.rows().get(0).get("b")).isNull();
        assertThat(t.rows().get(0).get("missing column")).isNull();
    }

    @Test
    void shortRowsReadTheMissingCellsAsEmpty() {
        CsvTable t = read("a,b,c\n1\n");

        assertThat(t.rows().get(0).get("a")).isEqualTo("1");
        assertThat(t.rows().get(0).get("c")).isNull();
    }

    @Test
    void refusesARowWithMoreValuesThanColumnsInsteadOfDroppingThem() {
        assertThatThrownBy(() -> read("code,description\nCS1,ok\nCS2,Lists, trees\n")).hasMessageStartingWith("Row 3 has more values");
        assertThat(read("a,b\n1,2,, \n").rows()).as("empty extra cells hold nothing to lose").hasSize(1);
    }

    @Test
    void findsTheSeparatorBelowBlankLines() {
        assertThat(read("\r\n\r\na;b\r\n1;2\r\n").rows().get(0).get("b")).isEqualTo("2");
    }

    @Test
    void refusesAFileThatIsNotUtf8() {
        // "José" as Windows-1252 saves it: é is the single byte E9, which is not UTF-8.
        byte[] windows = {'n', 'a', 'm', 'e', '\n', 'J', 'o', 's', (byte) 0xE9, '\n'};

        assertThatThrownBy(() -> CsvTable.read(windows)).hasMessageContaining("not UTF-8");
    }

    @Test
    void refusesEmptyFilesBrokenQuotesAndTooManyRows() {
        assertThatThrownBy(() -> read("  \n\n")).hasMessage("The file is empty.");
        assertThatThrownBy(() -> read("a,b\n\"open,1\n")).hasMessageStartingWith("The file is not valid CSV");

        StringBuilder big = new StringBuilder("a\n");
        for (int i = 0; i <= CsvTable.MAX_ROWS; i++) {
            big.append(i).append('\n');
        }
        assertThatThrownBy(() -> read(big.toString())).hasMessageContaining("more than 5,000 rows");
    }

    /** Downloads put a ' before text a spreadsheet would run; the same cases are in the frontend's download.test.ts. */
    @Test
    void takesOffTheMarkOfADownloadAndNothingElse() {
        CsvTable t = read("a\n'=1+1\n'- check question 3\n''=typed with a mark\n'\t@x\n'quoted' word\n=not marked\n-5\n");
        assertThat(t.rows()).extracting(r -> r.get("a")).containsExactly(
                "=1+1", "- check question 3", "'=typed with a mark", "@x", "'quoted' word", "=not marked", "-5");
    }
}
