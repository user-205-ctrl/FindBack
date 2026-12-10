package com.findback.ui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** 在逻辑坐标中绘制图标，随 Swing 的缩放因子渲染。 */
public final class IconFactory {
    public enum Symbol {
        HOME, SEARCH, LOST, FOUND, MATCH, DOCUMENT, CLAIM, MAIL, USER, SHIELD,
        CHECK, BOX, USERS, CHART, CLOCK, SETTINGS, LOGOUT, REFRESH, PIN,
        DEVICE, ID, BOOK, CUP, CLOTHING, KEY, PLUS, EYE, EYE_OFF, CLOSE, IMAGE
    }

    private IconFactory() {
    }

    public static Icon line(Symbol symbol, int size, Color color) {
        return new DrawnIcon(size, 24, canvas -> {
            canvas.setColor(color);
            canvas.setStroke(new BasicStroke(1.65f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            drawSymbol(canvas, symbol);
        });
    }

    public static Icon brand(int size) {
        return new DrawnIcon(size, 96, canvas -> {
            canvas.setColor(ThemeManager.ACCENT);
            canvas.fill(new RoundRectangle2D.Double(0, 0, 96, 96, 26, 26));
            Path2D pin = new Path2D.Double();
            pin.moveTo(48, 75);
            pin.curveTo(42, 67, 24, 54, 24, 40);
            pin.curveTo(24, 26, 34, 17, 48, 17);
            pin.curveTo(62, 17, 72, 26, 72, 40);
            pin.curveTo(72, 54, 54, 67, 48, 75);
            pin.closePath();
            canvas.setColor(ThemeManager.CARD);
            canvas.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            canvas.draw(pin);
            canvas.draw(new Ellipse2D.Double(36, 28, 18, 18));
            canvas.drawLine(52, 44, 60, 52);
        });
    }

    private static void drawSymbol(Graphics2D g, Symbol symbol) {
        switch (symbol) {
            case HOME -> {
                path(g, 3, 11, 12, 4, 21, 11);
                path(g, 6, 10, 6, 21, 10, 21, 10, 16, 14, 16, 14, 21, 18, 21, 18, 10);
            }
            case SEARCH, LOST -> {
                g.drawOval(4, 4, 12, 12);
                g.drawLine(14, 14, 21, 21);
                if (symbol == Symbol.LOST) {
                    g.drawLine(8, 10, 12, 10);
                }
            }
            case FOUND, BOX -> {
                path(g, 4, 8, 12, 4, 20, 8, 20, 17, 12, 21, 4, 17, 4, 8, 12, 12, 20, 8);
                g.drawLine(12, 12, 12, 21);
                if (symbol == Symbol.FOUND) {
                    g.drawLine(8, 6, 16, 10);
                }
            }
            case MATCH -> {
                g.drawOval(4, 7, 10, 10);
                g.drawOval(10, 7, 10, 10);
            }
            case DOCUMENT -> {
                path(g, 6, 3, 14, 3, 18, 7, 18, 21, 6, 21, 6, 3);
                path(g, 14, 3, 14, 7, 18, 7);
                g.drawLine(9, 12, 15, 12);
                g.drawLine(9, 16, 15, 16);
            }
            case CLAIM -> {
                g.drawRoundRect(5, 5, 14, 16, 3, 3);
                g.drawRoundRect(9, 3, 6, 4, 2, 2);
                path(g, 8, 14, 11, 17, 16, 11);
            }
            case MAIL -> {
                g.drawRoundRect(3, 5, 18, 14, 4, 4);
                path(g, 4, 7, 12, 13, 20, 7);
            }
            case EYE, EYE_OFF -> {
                Path2D eye = new Path2D.Double();
                eye.moveTo(2, 12);
                eye.quadTo(12, 0, 22, 12);
                eye.quadTo(12, 24, 2, 12);
                g.draw(eye);
                g.drawOval(9, 9, 6, 6);
                if (symbol == Symbol.EYE_OFF) g.drawLine(4, 20, 20, 4);
            }
            case CLOSE -> {
                g.drawLine(7, 7, 17, 17);
                g.drawLine(17, 7, 7, 17);
            }
            case IMAGE -> {
                g.drawRoundRect(3, 4, 18, 16, 3, 3);
                g.drawOval(7, 7, 3, 3);
                path(g, 4, 17, 10, 12, 14, 16, 17, 13, 20, 16);
            }
            case USER, USERS -> {
                g.drawOval(9, 4, 6, 6);
                g.drawArc(5, 12, 14, 14, 0, 180);
                if (symbol == Symbol.USERS) {
                    g.drawArc(16, 6, 4, 5, 270, 180);
                    g.drawArc(16, 13, 6, 11, 0, 100);
                }
            }
            case SHIELD, CHECK -> {
                if (symbol == Symbol.SHIELD) {
                    path(g, 5, 6, 12, 3, 19, 6, 19, 13, 16, 18, 12, 21, 8, 18, 5, 13, 5, 6);
                } else {
                    g.drawOval(3, 3, 18, 18);
                }
                path(g, 8, 12, 11, 15, 16, 9);
            }
            case CHART -> {
                path(g, 4, 4, 4, 20, 21, 20);
                g.drawLine(8, 16, 8, 12);
                g.drawLine(13, 16, 13, 8);
                g.drawLine(18, 16, 18, 5);
            }
            case CLOCK -> {
                g.drawOval(3, 3, 18, 18);
                path(g, 12, 7, 12, 12, 16, 15);
            }
            case SETTINGS -> {
                g.drawOval(8, 8, 8, 8);
                for (int index = 0; index < 8; index++) {
                    double angle = index * Math.PI / 4;
                    path(g, 12 + 6 * Math.cos(angle), 12 + 6 * Math.sin(angle),
                            12 + 9 * Math.cos(angle), 12 + 9 * Math.sin(angle));
                }
            }
            case LOGOUT -> {
                path(g, 11, 4, 5, 4, 5, 20, 11, 20);
                g.drawLine(10, 12, 21, 12);
                path(g, 17, 8, 21, 12, 17, 16);
            }
            case REFRESH -> {
                g.drawArc(4, 4, 16, 16, 40, 275);
                path(g, 20, 4, 20, 10, 14, 10);
            }
            case PIN -> {
                g.drawArc(6, 3, 12, 12, 0, 180);
                path(g, 6, 9, 8, 15, 12, 21, 16, 15, 18, 9);
                g.drawOval(10, 7, 4, 4);
            }
            case DEVICE -> {
                g.drawRoundRect(7, 3, 10, 18, 3, 3);
                g.drawLine(11, 17, 13, 17);
            }
            case ID -> {
                g.drawRoundRect(3, 5, 18, 14, 3, 3);
                g.drawOval(6, 8, 4, 4);
                g.drawArc(5, 13, 6, 6, 0, 180);
                g.drawLine(13, 10, 18, 10);
                g.drawLine(13, 14, 18, 14);
            }
            case BOOK -> {
                path(g, 3, 6, 8, 6, 12, 8, 16, 6, 21, 6, 21, 18, 16, 18, 12, 20, 8, 18, 3, 18, 3, 6);
                g.drawLine(12, 8, 12, 20);
            }
            case CUP -> {
                g.drawRoundRect(4, 6, 13, 13, 4, 4);
                g.drawArc(14, 8, 7, 7, 270, 180);
                g.drawLine(3, 21, 20, 21);
            }
            case CLOTHING -> path(g, 9, 4, 5, 6, 2, 10, 6, 13, 7, 11, 7, 20, 17, 20,
                    17, 11, 18, 13, 22, 10, 19, 6, 15, 4, 14, 7, 10, 7, 9, 4);
            case KEY -> {
                g.drawOval(4, 4, 9, 9);
                path(g, 12, 12, 20, 20, 22, 18, 19, 15, 17, 17);
                g.drawOval(7, 7, 2, 2);
            }
            case PLUS -> {
                g.drawOval(3, 3, 18, 18);
                g.drawLine(8, 12, 16, 12);
                g.drawLine(12, 8, 12, 16);
            }
        }
    }

    private static void path(Graphics2D canvas, double... coords) {
        Path2D line = new Path2D.Double();
        line.moveTo(coords[0], coords[1]);
        for (int index = 2; index < coords.length; index += 2) {
            line.lineTo(coords[index], coords[index + 1]);
        }
        canvas.draw(line);
    }

    private record DrawnIcon(int size, double reference, java.util.function.Consumer<Graphics2D> drawing)
            implements Icon {
        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                canvas.translate(x, y);
                canvas.scale(size / reference, size / reference);
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                drawing.accept(canvas);
            } finally {
                canvas.dispose();
            }
        }
    }
}
