package com.findback.ui;

import com.findback.exception.ItemException;
import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.ItemType;
import com.findback.model.ClaimStatus;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

final class ItemUi {
    private ItemUi() {
    }

    static JTextField text(String hint) {
        JTextField field = new JTextField();
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, hint);
        field.setPreferredSize(new Dimension(130, ThemeManager.FIELD_HEIGHT));
        return field;
    }

    static JTextField dateInput() {
        JTextField field = text("YYYY-MM-DD");
        explainDate(field);
        return field;
    }

    static void explainDate(JTextField field) {
        String hint = "手动输入日期，例如 2026-12-08";
        field.setToolTipText(hint);
        field.getAccessibleContext().setAccessibleDescription(hint);
    }

    static javax.swing.JToggleButton passwordToggle(javax.swing.JPasswordField field) {
        var button = new javax.swing.JToggleButton();
        ThemeManager.styleButton(button, ThemeManager.ButtonKind.ICON);
        button.setPreferredSize(new Dimension(ThemeManager.FORM_FIELD_HEIGHT, ThemeManager.FIELD_HEIGHT));
        char masked = field.getEchoChar();
        Runnable update = () -> {
            boolean visible = button.isSelected();
            field.setEchoChar(visible ? (char) 0 : masked);
            button.setIcon(IconFactory.line(visible ? IconFactory.Symbol.EYE_OFF : IconFactory.Symbol.EYE,
                    19, ThemeManager.TEXT_PRIMARY));
            String label = visible ? "隐藏密码" : "显示密码";
            button.setToolTipText(label);
            button.getAccessibleContext().setAccessibleName(label);
        };
        button.addItemListener(event -> update.run());
        update.run();
        return button;
    }

    static JPanel passwordEntry(javax.swing.JPasswordField field, javax.swing.JToggleButton toggle) {
        JPanel row = new JPanel(new BorderLayout(ThemeManager.SPACE_4, 0));
        row.setOpaque(false);
        row.add(field, BorderLayout.CENTER);
        row.add(toggle, BorderLayout.EAST);
        return row;
    }

    static JTextArea area(int rows) {
        JTextArea area = new JTextArea(rows, 20);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(BorderFactory.createEmptyBorder(7, 8, 7, 8));
        return area;
    }

    static JLabel label(String text, int size, boolean bold) {
        return ThemeManager.createLabel(text, ThemeManager.TEXT_PRIMARY, size, bold ? Font.BOLD : Font.PLAIN);
    }

    static JLabel tag(String text, Color ink, Color fill) {
        Badge label = new Badge();
        label.apply(text, new Tone(ink, fill));
        return label;
    }

    static JLabel statusTag(ItemStatus status) {
        Tone tone = tone(status);
        return tag(status.getLabel(), tone.ink(), tone.fill());
    }

    static JLabel statusTag(ClaimStatus status) {
        Tone tone = tone(status);
        return tag(status == ClaimStatus.APPROVED ? "等待交接" : status.getLabel(), tone.ink(), tone.fill());
    }

    static Tone tone(Enum<?> status) {
        return switch (status.name()) {
            case "PENDING_REVIEW" -> new Tone(ThemeManager.INK_AMBER, ThemeManager.SOFT_AMBER);
            case "CLAIM_VERIFYING", "APPROVED" -> new Tone(ThemeManager.INK_PURPLE, ThemeManager.SOFT_PURPLE);
            case "RECOVERED", "RETURNED", "ACTIVE" -> new Tone(ThemeManager.INK_GREEN, ThemeManager.SOFT_GREEN);
            case "REJECTED", "DISABLED" -> new Tone(ThemeManager.INK_RED, ThemeManager.SOFT_RED);
            case "PUBLISHED" -> new Tone(ThemeManager.INK_BLUE, ThemeManager.SOFT_BLUE);
            default -> new Tone(ThemeManager.TEXT_SECONDARY, ThemeManager.SOFT_GRAY);
        };
    }

    record Tone(Color ink, Color fill) { }

    static final class Badge extends JLabel {
        Badge() {
            putClientProperty("html.disable", true);
            setFont(getFont().deriveFont(Font.BOLD, (float) ThemeManager.CAPTION_SIZE));
            setBorder(BorderFactory.createEmptyBorder(3, ThemeManager.SPACE_8, 3, ThemeManager.SPACE_8));
        }

        void apply(String text, Tone tone) {
            setText(text);
            setForeground(tone.ink());
            setBackground(tone.fill());
        }

        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            var canvas = (java.awt.Graphics2D) graphics.create();
            try {
                canvas.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setColor(getBackground());
                canvas.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            } finally {
                canvas.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    static JLabel shortLabel(String text, int size, boolean bold) {
        JLabel value = label(text, size, bold);
        value.setMaximumSize(new Dimension(Integer.MAX_VALUE, value.getPreferredSize().height));
        value.setMinimumSize(new Dimension(0, value.getPreferredSize().height));
        // 前缀让来自数据库的文字始终按纯文本创建工具提示。
        value.setToolTipText("完整内容  " + text);
        return value;
    }

    static JPanel tags(ItemType type, ItemStatus status) {
        JPanel tags = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        tags.setOpaque(false);
        tags.add(tag(type.getLabel(), ThemeManager.INK_BLUE, ThemeManager.SOFT_BLUE));
        tags.add(statusTag(status));
        return tags;
    }

    static JPanel labelField(String text, JComponent input) {
        return labelField(text, input, input);
    }

    static JPanel labelField(String text, JComponent input, JComponent editor) {
        JPanel wrapper = new JPanel(new BorderLayout(0, ThemeManager.SPACE_4));
        wrapper.setOpaque(false);
        JLabel label = label(text, 13, true);
        label.setLabelFor(input);
        wrapper.add(label, BorderLayout.NORTH);
        wrapper.add(editor, BorderLayout.CENTER);
        wrapper.setMaximumSize(new Dimension(Integer.MAX_VALUE, wrapper.getPreferredSize().height));
        return wrapper;
    }

    static JScrollPane textPane(JTextArea area) {
        JScrollPane scroll = new JScrollPane(area, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(ThemeManager.BORDER));
        return scroll;
    }

    static JTextArea wrapped(String text) {
        JTextArea area = area(1);
        area.setText(text == null ? "" : text);
        area.setBorder(null);
        area.setOpaque(false);
        area.setEditable(false);
        area.setFocusable(false);
        area.setForeground(ThemeManager.TEXT_SECONDARY);
        return area;
    }

    static LocalDate date(String input, String label, boolean optional) {
        String value = input.strip();
        if (optional && value.isEmpty()) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.getYear() < 1 || date.getYear() > 9999 || value.length() != 10) {
                throw new DateTimeParseException("日期需采用四位年份", value, 0);
            }
            return date;
        } catch (DateTimeParseException e) {
            throw new ItemException(label + "请输入有效日期，格式为 YYYY-MM-DD。");
        }
    }

    static <T> JComboBox<T> combo(T[] values, boolean includeAll, Function<T, String> label) {
        JComboBox<T> combo = new JComboBox<>(values);
        if (includeAll) {
            combo.insertItemAt(null, 0);
            combo.setSelectedIndex(0);
        }
        combo.setPreferredSize(new Dimension(124, ThemeManager.FIELD_HEIGHT));
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            @SuppressWarnings("unchecked")
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                           boolean selected, boolean focused) {
                return super.getListCellRendererComponent(list, value == null ? "全部" : label.apply((T) value),
                        index, selected, focused);
            }
        });
        return combo;
    }

    static JComboBox<ItemCategory> categories(boolean includeAll) {
        return combo(ItemCategory.values(), includeAll, ItemCategory::getLabel);
    }

    static String locationLabel(ItemType type) {
        return type == ItemType.LOST ? "遗失地点" : "拾取地点";
    }

    static String dateLabel(ItemType type) {
        return type == ItemType.LOST ? "遗失日期" : "拾取日期";
    }
}
