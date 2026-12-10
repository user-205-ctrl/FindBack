package com.findback.ui;

import com.findback.config.AppConfig;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;

/** 第一阶段启动窗口，用于检查主题加载、窗口布局和按钮事件。 */
public final class StartupWindow extends JFrame {
    public StartupWindow() {
        super(AppConfig.NAME + " · " + AppConfig.CHINESE_NAME);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setContentPane(createContent());
        setMinimumSize(new Dimension(740, 430));
        setSize(960, 560);
        setLocationRelativeTo(null);
    }

    private JPanel createContent() {
        JPanel content = new JPanel(new BorderLayout());
        content.add(createSidebar(), BorderLayout.WEST);
        content.add(createMainArea(), BorderLayout.CENTER);
        return content;
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(216, 0));
        sidebar.setBackground(ThemeManager.SIDEBAR);
        sidebar.setBorder(BorderFactory.createEmptyBorder(36, 28, 28, 28));

        JPanel brand = createColumn();
        JLabel mark = new JLabel(new SearchMark());
        mark.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(mark);
        brand.add(Box.createVerticalStrut(16));
        brand.add(ThemeManager.createLabel(AppConfig.NAME, ThemeManager.CARD, 27, Font.BOLD));
        brand.add(Box.createVerticalStrut(4));
        brand.add(ThemeManager.createLabel(AppConfig.SLOGAN, ThemeManager.SIDEBAR_TEXT, 13, Font.PLAIN));

        sidebar.add(brand, BorderLayout.NORTH);
        sidebar.add(ThemeManager.createLabel(AppConfig.UNIVERSITY, ThemeManager.SIDEBAR_TEXT, 13, Font.PLAIN),
                BorderLayout.SOUTH);
        return sidebar;
    }

    private JPanel createMainArea() {
        JPanel main = new JPanel(new BorderLayout(0, 24));
        main.setBorder(BorderFactory.createEmptyBorder(36, 40, 26, 40));

        JPanel heading = createColumn();
        heading.add(ThemeManager.createLabel(AppConfig.CHINESE_NAME, ThemeManager.TEXT_PRIMARY, 32, Font.BOLD));
        heading.add(Box.createVerticalStrut(10));
        heading.add(ThemeManager.createLabel(AppConfig.DESIGN_MOTTO, ThemeManager.TEXT_SECONDARY, 15, Font.PLAIN));
        main.add(heading, BorderLayout.NORTH);

        // 侧边栏宽度固定，主内容随窗口宽度调整，测试卡片在可用高度内居中。
        JPanel center = new JPanel(new GridBagLayout());
        GridBagConstraints cardConstraints = new GridBagConstraints();
        cardConstraints.weightx = 1;
        cardConstraints.fill = GridBagConstraints.HORIZONTAL;
        center.add(createTestCard(), cardConstraints);
        main.add(center, BorderLayout.CENTER);
        main.add(ThemeManager.createLabel("版本 " + AppConfig.VERSION, ThemeManager.TEXT_SECONDARY, 12, Font.PLAIN),
                BorderLayout.SOUTH);
        return main;
    }

    private JPanel createTestCard() {
        JPanel card = ThemeManager.createCard();
        card.setLayout(new BorderLayout(0, 24));

        JPanel copy = createColumn();
        copy.add(ThemeManager.createLabel("启动测试", ThemeManager.TEXT_PRIMARY, 22, Font.BOLD));
        copy.add(Box.createVerticalStrut(8));
        copy.add(ThemeManager.createLabel("点击下方按钮，检查主题与界面响应。",
                ThemeManager.TEXT_SECONDARY, 14, Font.PLAIN));

        JLabel status = ThemeManager.createLabel("等待测试", ThemeManager.TEXT_SECONDARY, 13, Font.PLAIN);
        JButton testButton = new JButton("运行测试");
        testButton.setMargin(new Insets(9, 18, 9, 18));
        testButton.addActionListener(event -> updateTestStatus(status));
        getRootPane().setDefaultButton(testButton);

        JPanel actions = new JPanel(new BorderLayout(16, 0));
        actions.setOpaque(false);
        actions.add(testButton, BorderLayout.WEST);
        actions.add(status, BorderLayout.CENTER);

        card.add(copy, BorderLayout.CENTER);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void updateTestStatus(JLabel status) {
        // 按钮能够触发事件，同时检查当前实际生效的外观。
        if (UIManager.getLookAndFeel() instanceof FlatLightLaf) {
            status.setText("测试通过，主题与按钮响应正常");
            status.setForeground(ThemeManager.SUCCESS_TEXT);
        } else {
            status.setText("按钮响应正常，FlatLaf 主题未生效");
            status.setForeground(ThemeManager.TEXT_PRIMARY);
        }
    }

    private JPanel createColumn() {
        JPanel column = new JPanel();
        column.setOpaque(false);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        return column;
    }

    private static final class SearchMark implements Icon {
        private static final int SIZE = 42;

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                canvas.translate(x, y);
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setColor(ThemeManager.ACCENT);
                canvas.fillRoundRect(0, 0, SIZE, SIZE, 13, 13);
                canvas.setColor(ThemeManager.CARD);
                canvas.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                canvas.drawOval(11, 11, 15, 15);
                canvas.drawLine(24, 24, 31, 31);
            } finally {
                canvas.dispose();
            }
        }
    }
}
