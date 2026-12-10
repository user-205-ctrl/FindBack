package com.findback.ui;

import com.findback.config.AppConfig;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/** 在共享品牌区域绘制定位标记和地图线条。 */
final class BrandPanel extends JPanel {
    private static final Color MAP_LINE = new Color(0x2A4558);

    BrandPanel() {
        super(new GridBagLayout());
        setBackground(ThemeManager.SIDEBAR);
        setBorder(BorderFactory.createEmptyBorder(26, 34, 26, 24));

        JPanel identity = new JPanel();
        identity.setOpaque(false);
        identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));
        identity.add(new JLabel(IconFactory.brand(96)));
        identity.add(Box.createVerticalStrut(23));
        identity.add(ThemeManager.createLabel(AppConfig.NAME, ThemeManager.CARD, 49, Font.BOLD));
        identity.add(Box.createVerticalStrut(6));
        identity.add(ThemeManager.createLabel(AppConfig.SLOGAN, ThemeManager.SIDEBAR_TEXT, 22, Font.PLAIN));
        identity.add(Box.createVerticalStrut(24));
        identity.add(ThemeManager.createLabel(AppConfig.DESIGN_MOTTO, ThemeManager.SIDEBAR_TEXT, 14, Font.PLAIN));

        GridBagConstraints placement = new GridBagConstraints();
        placement.weightx = 1;
        placement.anchor = GridBagConstraints.LINE_START;
        placement.insets = new Insets(0, 10, 0, 0);
        add(identity, placement);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setColor(MAP_LINE);
            double width = getWidth();
            double height = getHeight();
            for (int index = 0; index < 4; index++) {
                double offset = index * 24.0;
                canvas.draw(new Ellipse2D.Double(width * 0.46 - offset, height * 0.67 - offset,
                        width * 0.92 + offset * 2, height * 0.55 + offset * 2));
            }

            Path2D route = new Path2D.Double();
            route.moveTo(-24, height * 0.91);
            route.curveTo(width * 0.30, height * 0.91, width * 0.28, height * 0.78, width * 0.59, height * 0.81);
            route.curveTo(width * 0.78, height * 0.83, width * 0.84, height * 0.74, width + 20, height * 0.73);
            canvas.draw(route);
            canvas.fill(new Ellipse2D.Double(width * 0.59 - 3, height * 0.81 - 3, 6, 6));
        } finally {
            canvas.dispose();
        }
    }

}
