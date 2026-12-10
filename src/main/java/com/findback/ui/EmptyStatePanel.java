package com.findback.ui;

import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;

/** 空数据、加载和错误状态可共享的内容卡。 */
public final class EmptyStatePanel extends JPanel {
    public EmptyStatePanel(Symbol icon, String title, String message, JButton... actions) {
        super(new BorderLayout());
        setOpaque(false);
        JPanel card = ThemeManager.createCard(21);
        JPanel column = UiLayout.column();
        center(column, UiLayout.iconTile(IconFactory.line(icon, 25, ThemeManager.SUCCESS_TEXT),
                48, ThemeManager.SOFT_TEAL, 20));
        column.add(Box.createVerticalStrut(10));
        center(column, ThemeManager.createLabel(title, ThemeManager.TEXT_PRIMARY, 17, Font.BOLD));
        column.add(Box.createVerticalStrut(5));
        center(column, ThemeManager.createLabel(message, ThemeManager.TEXT_SECONDARY, 13, Font.PLAIN));
        if (actions.length > 0) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
            row.setOpaque(false);
            for (JButton button : actions) {
                row.add(button);
            }
            column.add(Box.createVerticalStrut(13));
            center(column, row);
        }
        card.setLayout(new BorderLayout());
        card.add(column, BorderLayout.CENTER);
        add(card, BorderLayout.CENTER);
    }

    private static void center(JPanel column, javax.swing.JComponent component) {
        component.setAlignmentX(Component.CENTER_ALIGNMENT);
        column.add(component);
    }
}
