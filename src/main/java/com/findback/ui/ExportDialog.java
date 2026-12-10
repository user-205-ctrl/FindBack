package com.findback.ui;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import java.awt.Component;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class ExportDialog {
    private ExportDialog() { }

    static Destination choose(Component parent, String suggestedName) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择 CSV 保存位置");
        chooser.setSelectedFile(new java.io.File(suggestedName));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return null;
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = path.resolveSibling(path.getFileName() + ".csv");
        }
        boolean replace = Files.exists(path);
        if (replace && !ClaimDialogs.confirm(parent, "确认覆盖", "该文件已存在，是否覆盖？")) return null;
        return new Destination(path, replace);
    }

    static void saved(Component parent, Path path) {
        JOptionPane.showMessageDialog(parent, "已保存到 " + path, "导出完成", JOptionPane.INFORMATION_MESSAGE);
    }

    record Destination(Path path, boolean replace) { }
}
