package com.findback.ui;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JDialog;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.util.function.BooleanSupplier;

final class UiLayout {
    private UiLayout() {
    }

    static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    static JPanel page() {
        JPanel panel = new ScrollColumn();
        int gap = ThemeManager.PAGE_SPACE;
        panel.setBorder(BorderFactory.createEmptyBorder(gap, gap, gap, gap));
        return panel;
    }

    static void add(JPanel column, JComponent child) {
        child.setAlignmentX(Component.LEFT_ALIGNMENT);
        column.add(child);
    }

    static JScrollPane scroll(JComponent content, Color background) {
        JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(background);
        scroll.getVerticalScrollBar().setUnitIncrement(22);
        scroll.setFocusable(false);
        return scroll;
    }

    static JButton action(String title, IconFactory.Symbol symbol, Runnable handler) {
        return action(title, symbol, ThemeManager.ButtonKind.SECONDARY, handler);
    }

    static JButton action(String title, IconFactory.Symbol symbol, ThemeManager.ButtonKind kind, Runnable handler) {
        JButton button = button(title, kind);
        if (symbol != null) button.setIcon(IconFactory.line(symbol, 17, ThemeManager.TEXT_PRIMARY));
        button.addActionListener(event -> handler.run());
        return button;
    }

    static JButton button(String title, ThemeManager.ButtonKind kind) {
        JButton button = new JButton(title) {
            @Override
            public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                return new Dimension(size.width, Math.max(ThemeManager.FIELD_HEIGHT, size.height));
            }
        };
        ThemeManager.styleButton(button, kind);
        return button;
    }

    static JPanel alignAction(JButton action) {
        JPanel wrapper = new JPanel(new java.awt.BorderLayout());
        wrapper.setOpaque(false);
        JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.TRAILING, 0, 0));
        row.setOpaque(false);
        row.add(action);
        wrapper.add(row, java.awt.BorderLayout.SOUTH);
        return wrapper;
    }

    static void escapeToClose(JDialog dialog, BooleanSupplier canClose) {
        var root = dialog.getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "findback.dismiss");
        root.getActionMap().put("findback.dismiss", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                if (canClose.getAsBoolean()) dialog.dispose();
            }
        });
    }

    static JLabel iconTile(Icon icon, int size, Color background, int arc) {
        JLabel label = new JLabel(icon) {
            @Override
            protected void paintComponent(Graphics graphics) {
                java.awt.Graphics2D canvas = (java.awt.Graphics2D) graphics.create();
                try {
                    canvas.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    canvas.setColor(background);
                    canvas.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
                } finally {
                    canvas.dispose();
                }
                super.paintComponent(graphics);
            }
        };
        Dimension dimensions = new Dimension(size, size);
        label.setPreferredSize(dimensions);
        label.setMinimumSize(dimensions);
        label.setMaximumSize(dimensions);
        return label;
    }

    private static final class ScrollColumn extends JPanel implements Scrollable {
        ScrollColumn() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return 22;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(22, visible.height - 22);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
