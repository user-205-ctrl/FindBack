package com.findback.ui;

import com.findback.ui.IconFactory.Symbol;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;

/** 统一的统计值、单位说明和分类图标。 */
public final class StatCard extends JPanel {
    public StatCard(String title, long count, String detail, Symbol symbol, Color tile, Color iconColor) {
        this(title, count, detail, symbol, tile, iconColor, null);
    }

    StatCard(String title, long count, String detail, Symbol symbol, Color tile, Color iconColor, Runnable navigate) {
        super(new BorderLayout());
        setOpaque(false);
        JPanel card = ThemeManager.createCard(16);
        card.setLayout(new BorderLayout(8, 5));
        JPanel labelRow = new JPanel(new BorderLayout(6, 0));
        labelRow.setOpaque(false);
        labelRow.add(ThemeManager.createLabel(title, ThemeManager.TEXT_PRIMARY, 14, Font.BOLD), BorderLayout.CENTER);
        labelRow.add(UiLayout.iconTile(IconFactory.line(symbol, 19, iconColor), 34, tile, 14), BorderLayout.EAST);
        card.add(labelRow, BorderLayout.NORTH);
        JLabel number = ThemeManager.createLabel(Long.toString(count), ThemeManager.TEXT_PRIMARY, 29, Font.BOLD);
        number.getAccessibleContext().setAccessibleName(title + " " + count);
        card.add(number, BorderLayout.CENTER);
        JLabel caption = ThemeManager.createLabel(detail, ThemeManager.TEXT_SECONDARY, 12, Font.PLAIN);
        caption.setBorder(BorderFactory.createEmptyBorder(1, 0, 2, 0));
        if (navigate == null) {
            card.add(caption, BorderLayout.SOUTH);
        } else {
            card.add(UiLayout.action(detail, Symbol.REFRESH, navigate), BorderLayout.SOUTH);
            var click = new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                    if (javax.swing.SwingUtilities.isLeftMouseButton(event)) navigate.run();
                }
            };
            for (var component : new java.awt.Component[]{card, number, labelRow, labelRow.getComponent(0),
                    labelRow.getComponent(1)}) {
                component.addMouseListener(click);
                component.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            }
        }
        add(card);
    }
}
