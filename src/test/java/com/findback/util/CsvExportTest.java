package com.findback.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CsvExportTest {
    @TempDir Path root;

    @Test
    void preservesChineseCommaDoubleQuotesAndLineBreak() throws Exception {
        Path path = CsvExport.write(root.resolve("中文.csv"), false,
                rows -> rows.row("餐厅,二楼", "包含\"引号\"", "先一行\n再一行"));
        assertEquals("\uFEFF\"餐厅,二楼\",\"包含\"\"引号\"\"\",\"先一行\n再一行\"\r\n", Files.readString(path));
    }

    @Test
    void quotesFormulaLikeTextAndKeepsNumericValues() throws Exception {
        Path path = CsvExport.write(root.resolve("safe.csv"), false,
                rows -> rows.row("=1+1", "+2", "-3", "@地点", "  =4", "\u00a0＋5", -6, "普通文字"));
        assertEquals("\uFEFF\"'=1+1\",\"'+2\",\"'-3\",\"'@地点\",\"'  =4\",\"'\u00a0＋5\",\"-6\",\"普通文字\"\r\n",
                Files.readString(path));
    }

    @Test
    void avoidsOverwritingWithoutPermissionOrPublishingIncompleteFiles() throws Exception {
        Path path = Files.writeString(root.resolve("existing.csv"), "原始内容");
        assertThrows(IOException.class, () -> CsvExport.write(path, false, rows -> rows.row("另一份文件")));
        assertEquals("原始内容", Files.readString(path));
        assertThrows(IOException.class, () -> CsvExport.write(path, true, rows -> {
            rows.row("只写了一行");
            throw new IOException("模拟写入失败");
        }));
        assertEquals("原始内容", Files.readString(path));
        assertEquals(path, CsvExport.write(path, true, rows -> rows.row("已确认覆盖")));
        assertTrue(Files.readString(path).contains("已确认覆盖"));
    }
}
