package com.findback.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** UTF-8 CSV，先完整写入临时文件，再保存到用户确认的位置。 */
public final class CsvExport {
    private CsvExport() { }

    public static Path write(Path path, boolean replace, Rows rows) throws IOException {
        Path result = path.toAbsolutePath().normalize();
        if (Files.isDirectory(result, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("保存路径指向目录。");
        }
        Path temporary = Files.createTempFile(result.getParent(), ".findback-", ".csv");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                // BOM 便于常用表格软件从文件打开时识别 UTF-8。
                writer.write('\uFEFF');
                rows.write(columns -> {
                    for (int i = 0; i < columns.length; i++) {
                        if (i > 0) writer.write(',');
                        writer.write(escape(columns[i]));
                    }
                    writer.write("\r\n");
                });
            }
            if (replace) {
                Files.move(temporary, result, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporary, result);
            }
            return result;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String escape(Object value) {
        String text = value == null ? "" : value.toString();
        if (value instanceof CharSequence && !text.isEmpty()) {
            String start = text.replaceFirst("^[\\p{javaWhitespace}\\p{Z}\\uFEFF]+", "");
            if ("\t\r\n".indexOf(text.charAt(0)) >= 0
                    || (!start.isEmpty() && "=+-@＝＋－＠".indexOf(start.charAt(0)) >= 0)) {
                text = "'" + text;
            }
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    @FunctionalInterface
    public interface Rows {
        void write(RowWriter writer) throws IOException;
    }

    @FunctionalInterface
    public interface RowWriter {
        void row(Object... columns) throws IOException;
    }
}
