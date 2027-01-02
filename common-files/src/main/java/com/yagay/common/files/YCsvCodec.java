package com.yagay.common.files;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** RFC 4180 CSV codec with bounded rows, columns, cell and total size. */
public final class YCsvCodec {
    public static final int MAX_ROWS = 100_000;
    public static final int MAX_COLUMNS = 256;
    public static final int MAX_CELL_CHARS = 65_536;
    public static final int MAX_TOTAL_CHARS = 8 * 1024 * 1024;

    private YCsvCodec() {}

    public static String format(List<List<String>> rows) {
        return format(rows, ',', false);
    }

    public static String format(List<List<String>> rows, char delimiter, boolean neutralizeFormulas) {
        if (rows == null || rows.size() > MAX_ROWS) throw new IllegalArgumentException("row limit");
        StringBuilder out = new StringBuilder();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row == null || row.size() > MAX_COLUMNS) throw new IllegalArgumentException("column limit");
            if (rowIndex > 0) out.append("\r\n");
            for (int column = 0; column < row.size(); column++) {
                if (column > 0) out.append(delimiter);
                String cell = row.get(column) == null ? "" : row.get(column);
                if (cell.length() > MAX_CELL_CHARS) throw new IllegalArgumentException("cell limit");
                if (neutralizeFormulas && !cell.isEmpty() && isFormulaPrefix(cell.charAt(0))) cell = "'" + cell;
                out.append(escape(cell, delimiter));
                if (out.length() > MAX_TOTAL_CHARS) throw new IllegalArgumentException("CSV size limit");
            }
        }
        return out.toString();
    }

    private static boolean isFormulaPrefix(char value) {
        return value == '=' || value == '+' || value == '-' || value == '@' || value == '\t' || value == '\r';
    }

    private static String escape(String cell, char delimiter) {
        boolean quote = false;
        for (int i = 0; i < cell.length(); i++) {
            char value = cell.charAt(i);
            if (value == delimiter || value == '"' || value == '\r' || value == '\n') { quote = true; break; }
        }
        if (!quote) return cell;
        return "\"" + cell.replace("\"", "\"\"") + "\"";
    }

    public static List<List<String>> parse(String text) throws IOException {
        return parse(text, ',');
    }

    public static List<List<String>> parse(String text, char delimiter) throws IOException {
        if (text == null) throw new IllegalArgumentException("CSV text");
        if (text.length() > MAX_TOTAL_CHARS) throw new IOException("CSV size limit");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean cellStarted = false;
        boolean afterQuote = false;
        int i = 0;
        while (i < text.length()) {
            char value = text.charAt(i++);
            if (inQuotes) {
                if (value == '"') {
                    if (i < text.length() && text.charAt(i) == '"') { cell.append('"'); i++; }
                    else { inQuotes = false; afterQuote = true; }
                } else {
                    cell.append(value);
                    if (cell.length() > MAX_CELL_CHARS) throw new IOException("CSV cell limit");
                }
                continue;
            }
            if (afterQuote && value != delimiter && value != '\r' && value != '\n')
                throw new IOException("invalid CSV quote");
            if (value == '"' && cell.length() == 0 && !cellStarted) {
                inQuotes = true;
                cellStarted = true;
                afterQuote = false;
            } else if (value == delimiter) {
                row.add(cell.toString());
                if (row.size() > MAX_COLUMNS) throw new IOException("CSV column limit");
                cell.setLength(0);
                cellStarted = false;
                afterQuote = false;
            } else if (value == '\r' || value == '\n') {
                if (value == '\r' && i < text.length() && text.charAt(i) == '\n') i++;
                row.add(cell.toString());
                if (row.size() > MAX_COLUMNS) throw new IOException("CSV column limit");
                rows.add(Collections.unmodifiableList(row));
                if (rows.size() > MAX_ROWS) throw new IOException("CSV row limit");
                row = new ArrayList<>();
                cell.setLength(0);
                cellStarted = false;
                afterQuote = false;
            } else {
                cell.append(value);
                cellStarted = true;
                afterQuote = false;
                if (cell.length() > MAX_CELL_CHARS) throw new IOException("CSV cell limit");
            }
        }
        if (inQuotes) throw new IOException("unterminated CSV quote");
        if (cellStarted || cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            if (row.size() > MAX_COLUMNS) throw new IOException("CSV column limit");
            rows.add(Collections.unmodifiableList(row));
            if (rows.size() > MAX_ROWS) throw new IOException("CSV row limit");
        }
        return Collections.unmodifiableList(rows);
    }
}
