package com.educationalproject.studentlms.util;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A CSV file with a header row, as spreadsheets save it: UTF-8 with or without Excel's byte-order mark, comma or
 * semicolon as separator, and quoted fields that may hold separators or line breaks. Rows that are entirely blank
 * are skipped. The mark that keeps our own downloads from running as formulas is taken off. Each row keeps its number as a spreadsheet shows it (the header is row 1).
 */
public record CsvTable(List<String> header, List<Row> rows) {

    public static final int MAX_ROWS = 5_000;

    /** A cell our downloads marked with a ' in front, so a spreadsheet does not run it (frontend, lib/download.ts). */
    private static final java.util.regex.Pattern MARKED = java.util.regex.Pattern.compile("^'+[ \\t\\r\\n]*[=+\\-@]");

    /** One data row; values are trimmed, and empty cells read as null. */
    public record Row(long number, Map<String, String> values) {
        public String get(String column) {
            return values.get(key(column));
        }
    }

    /** Header names are matched ignoring case and surrounding spaces. */
    public static String key(String column) {
        return column.trim().toLowerCase(Locale.ROOT);
    }

    public static CsvTable read(byte[] bytes) {
        String text = decode(bytes);
        if (text.isBlank()) {
            throw new IllegalArgumentException("The file is empty.");
        }
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(separator(text))
                .setIgnoreEmptyLines(false) // so a row's record number stays its line number
                .setTrim(true)
                .get();
        List<String> header = null;
        List<Row> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            for (CSVRecord record : parser) {
                if (isBlank(record)) {
                    continue;
                }
                if (header == null) {
                    header = record.toList();
                    continue;
                }
                if (rows.size() == MAX_ROWS) {
                    throw new IllegalArgumentException("The file has more than " + String.format("%,d", MAX_ROWS)
                            + " rows. Split it into smaller files.");
                }
                // Dropping them would lose what follows a comma that was typed without quotes.
                for (int i = header.size(); i < record.size(); i++) {
                    if (!record.get(i).isBlank()) {
                        throw new IllegalArgumentException("Row " + record.getRecordNumber() + " has more values than there are"
                                + " columns. Put quotes around a value that contains the separator.");
                    }
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (int i = 0; i < header.size(); i++) {
                    String value = i < record.size() ? unmarked(record.get(i)) : "";
                    values.put(key(header.get(i)), value.isEmpty() ? null : value);
                }
                rows.add(new Row(record.getRecordNumber(), Collections.unmodifiableMap(values)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (UncheckedIOException e) {
            // Commons CSV reports a broken quote this way.
            throw new IllegalArgumentException("The file is not valid CSV: " + e.getCause().getMessage());
        }
        return new CsvTable(List.copyOf(header), List.copyOf(rows));
    }

    private static String unmarked(String value) {
        return MARKED.matcher(value).find() ? value.substring(1).strip() : value;
    }

    /** Strict UTF-8, so a file saved in another encoding is refused rather than read with broken letters. */
    private static String decode(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            return text.startsWith("﻿") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("The file is not UTF-8 text. In Excel, save it as \"CSV UTF-8\".");
        }
    }

    /** Excel in some languages saves with semicolons: whichever the header line uses more is the separator. */
    private static char separator(String text) {
        String first = text.lines().filter(l -> !l.isBlank()).findFirst().orElse("");
        long semicolons = first.chars().filter(c -> c == ';').count();
        long commas = first.chars().filter(c -> c == ',').count();
        return semicolons > commas ? ';' : ',';
    }

    private static boolean isBlank(CSVRecord record) {
        for (String value : record) {
            if (!value.isBlank()) {
                return false;
            }
        }
        return true;
    }
}
