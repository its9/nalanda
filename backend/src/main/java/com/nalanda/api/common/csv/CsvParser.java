package com.nalanda.api.common.csv;

import java.util.ArrayList;
import java.util.List;

public final class CsvParser {

    private CsvParser() {
    }

    public static List<List<String>> parse(String csv) {
        String content = csv.startsWith("\uFEFF") ? csv.substring(1) : csv;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < content.length(); index++) {
            char character = content.charAt(index);
            if (quoted) {
                if (character == '"' && index + 1 < content.length() && content.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else if (character == '"') {
                    quoted = false;
                } else {
                    field.append(character);
                }
            } else if (character == '"' && field.isEmpty()) {
                quoted = true;
            } else if (character == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (character == '\n' || character == '\r') {
                row.add(field.toString());
                field.setLength(0);
                if (!row.stream().allMatch(String::isBlank)) rows.add(row);
                row = new ArrayList<>();
                if (character == '\r' && index + 1 < content.length() && content.charAt(index + 1) == '\n') index++;
            } else {
                field.append(character);
            }
        }
        if (quoted) throw new IllegalArgumentException("The CSV file contains an unterminated quoted field");
        if (!row.isEmpty() || !field.isEmpty()) {
            row.add(field.toString());
            if (!row.stream().allMatch(String::isBlank)) rows.add(row);
        }
        return rows;
    }
}
