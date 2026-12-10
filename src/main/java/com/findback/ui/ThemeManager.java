package com.findback.ui;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.List;

/** 初始化全局外观，并提供页面共享的颜色、字体和卡片样式。 */
public final class ThemeManager {
    public static final Color SIDEBAR = new Color(0x142638);
    public static final Color NAV_SELECTED = new Color(0x234B56);
    public static final Color NAV_HOVER = new Color(0x1C3748);
    public static final Color ACCENT = new Color(0x0D9488);
    public static final Color BACKGROUND = new Color(0xF3F6FA);
    public static final Color CARD = new Color(0xFFFFFF);
    public static final Color TEXT_PRIMARY = new Color(0x162B3D);
    public static final Color TEXT_SECONDARY = new Color(0x64748B);
    public static final Color SIDEBAR_TEXT = new Color(0xB5C6D6);
    public static final Color BORDER = new Color(0xDBE2EA);
    public static final Color ERROR = new Color(0xDC2626);
    public static final Color SUCCESS = new Color(0x16A34A);
    public static final Color SUCCESS_TEXT = new Color(0x0F766E);
    public static final Color SOFT_TEAL = new Color(0xE6F5F2);
    public static final Color SOFT_BLUE = new Color(0xECF2FA);
    public static final Color SOFT_AMBER = new Color(0xFCF1E4);
    public static final Color INK_BLUE = new Color(0x365D84);
    public static final Color INK_AMBER = new Color(0x906128);
    public static final Color SOFT_PURPLE = new Color(0xF1EAFE);
    public static final Color INK_PURPLE = new Color(0x65439A);
    public static final Color SOFT_GREEN = new Color(0xE4F5E9);
    public static final Color INK_GREEN = new Color(0x17613C);
    public static final Color SOFT_RED = new Color(0xFDEBED);
    public static final Color INK_RED = new Color(0xA42437);
    public static final Color SOFT_GRAY = new Color(0xEDF0F4);
    public static final int SPACE_4 = 4;
    public static final int SPACE_8 = 8;
    public static final int SPACE_12 = 12;
    public static final int SPACE_16 = 16;
    public static final int PAGE_SPACE = 24;
    public static final int SPACE_32 = 32;
    public static final int FORM_SPACE = SPACE_16;
    public static final int FIELD_HEIGHT = 36;
    public static final int FORM_FIELD_HEIGHT = 42;
    public static final int TITLE_SIZE = 28;
    public static final int SECTION_SIZE = 18;
    public static final int BODY_SIZE = 14;
    public static final int CAPTION_SIZE = 12;

    private static final Color ACCENT_HOVER = new Color(0x0F766E);
    private static final Color ACCENT_PRESSED = new Color(0x115E59);
    private static final int COMPONENT_ARC = 12;
    private static final int CARD_ARC = 24;
    private static final int DEFAULT_FONT_SIZE = BODY_SIZE;

    private ThemeManager() {
    }

    public static void install() {
        // 让 FlatLaf 用同一主题色生成焦点、选中等交互样式。
        FlatLaf.setSystemColorGetter(name -> "accent".equals(name) ? ACCENT : null);
        if (!FlatLightLaf.setup()) {
            throw new IllegalStateException("无法初始化 FindBack 界面主题");
        }

        // 保留系统字体兜底，并优先选择已安装的中文字体。
        Font defaultFont = UIManager.getFont("Label.font");
        UIManager.put("defaultFont", new FontUIResource(
                selectFontFamily(defaultFont.getFamily()), Font.PLAIN, DEFAULT_FONT_SIZE));
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Label.foreground", TEXT_PRIMARY);
        UIManager.put("Component.arc", COMPONENT_ARC);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.focusedBorderColor", ACCENT);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Button.arc", COMPONENT_ARC);
        UIManager.put("Button.iconTextGap", SPACE_8);
        UIManager.put("TextComponent.arc", COMPONENT_ARC);
        // Swing 根窗格的默认按钮用于当前页面的主要操作。
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", CARD);
        UIManager.put("Button.default.hoverBackground", ACCENT_HOVER);
        UIManager.put("Button.default.pressedBackground", ACCENT_PRESSED);
        UIManager.put("Button.default.borderColor", ACCENT);
        UIManager.put("Button.disabledBackground", new Color(0xE4ECEF));
        UIManager.put("Button.disabledText", new Color(0x536674));
        UIManager.put("TableHeader.background", SOFT_BLUE);
        UIManager.put("TableHeader.foreground", TEXT_PRIMARY);
        UIManager.put("Table.selectionBackground", SOFT_TEAL);
        UIManager.put("Table.selectionForeground", TEXT_PRIMARY);
    }

    enum ButtonKind {
        PRIMARY("background: #0D9488; foreground: #092C29; borderColor: #0D9488; "
                + "hoverBackground: #34A99C; pressedBackground: #65C4B8"),
        SECONDARY("background: #FFFFFF; borderColor: #DBE2EA; hoverBackground: #ECF2FA; pressedBackground: #DDE6F0"),
        DANGER("background: #FDEBED; foreground: #A42437; borderColor: #EABBC2; "
                + "hoverBackground: #F8D6DB; pressedBackground: #F3BEC7"),
        ICON("background: #F3F6FA; borderColor: #DBE2EA; hoverBackground: #E6F5F2; pressedBackground: #CCEAE4");

        private final String style;

        ButtonKind(String style) {
            this.style = style;
        }
    }

    static void styleButton(javax.swing.AbstractButton button, ButtonKind kind) {
        button.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE, kind.style);
        button.setIconTextGap(SPACE_8);
        button.revalidate();
    }

    private static String selectFontFamily(String fallback) {
        List<String> installedFonts =
                Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String family : List.of("Microsoft YaHei UI", "PingFang SC", "Noto Sans CJK SC")) {
            if (installedFonts.contains(family)) {
                return family;
            }
        }
        return fallback;
    }

    public static JLabel createLabel(String text, Color color, int size, int style) {
        JLabel label = new JLabel();
        // 昵称、地点和名称可能来自数据库，按纯文本显示。
        label.putClientProperty("html.disable", true);
        label.setText(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(style, (float) size));
        return label;
    }

    public static JPanel createCard() {
        return createCard(26, 28, false);
    }

    public static JPanel createCard(int padding) {
        return createCard(padding, padding, false);
    }

    static JPanel createHoverCard(int padding) {
        return createCard(padding, padding, true);
    }

    private static JPanel createCard(int vertical, int horizontal, boolean hover) {
        JPanel card = new RoundedCard();
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(vertical, horizontal, vertical, horizontal));
        if (hover) {
            card.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent event) {
                    card.setForeground(ACCENT);
                    card.repaint();
                }

                @Override
                public void mouseExited(MouseEvent event) {
                    card.setForeground(BORDER);
                    card.repaint();
                }
            });
        }
        return card;
    }

    private static final class RoundedCard extends JPanel {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);

            // 每次按实际大小绘制卡片，缩放窗口时圆角和边框随之更新。
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                RoundRectangle2D outline =
                        new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, CARD_ARC, CARD_ARC);
                canvas.setColor(CARD);
                canvas.fill(outline);
                canvas.setColor(ACCENT.equals(getForeground()) ? ACCENT : BORDER);
                canvas.draw(outline);
            } finally {
                canvas.dispose();
            }
        }
    }
}
