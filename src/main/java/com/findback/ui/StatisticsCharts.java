package com.findback.ui;

import com.findback.model.StatisticsData.Bucket;
import com.findback.model.StatisticsData.Day;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class StatisticsCharts {
    private static final Color[] COLORS = {ThemeManager.ACCENT, ThemeManager.INK_BLUE, new Color(0xC87925),
            new Color(0x7061AA), new Color(0xBA546E), new Color(0x4C7F42), new Color(0x327C92)};
    private static final String[] SERIES = {"寻物发布", "招领发布", "实际归还"};
    private static final DateTimeFormatter AXIS_DATE = DateTimeFormatter.ofPattern("MM-dd");

    private StatisticsCharts() { }

    static JPanel line(String title, List<Day> days) {
        JPanel legend = flowLegend(title);
        for (int i = 0; i < SERIES.length; i++) legend.add(legendLabel(SERIES[i], i));
        return chart(legend, new Trend(days));
    }

    static JPanel donut(String title, List<Bucket> data) {
        JPanel heading = flowLegend(title);
        JPanel card = chart(heading, new Donut(data));
        JPanel legend = new JPanel(new GridLayout(0, 2, 5, 4));
        legend.setOpaque(false);
        for (int i = 0; i < data.size(); i++) {
            Bucket row = data.get(i);
            legend.add(legendLabel(row.label() + " " + row.count(), i));
        }
        card.add(legend, BorderLayout.SOUTH);
        return card;
    }

    static JPanel bars(String title, List<Bucket> data) {
        return chart(flowLegend(title), new Bars(data));
    }

    private static JPanel flowLegend(String title) {
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 3));
        header.setOpaque(false);
        header.add(ItemUi.label(title, 17, true));
        return header;
    }

    private static JLabel legendLabel(String text, int index) {
        JLabel label = ItemUi.label(text, 12, false);
        label.setForeground(COLORS[index % COLORS.length]);
        return label;
    }

    private static JPanel chart(JPanel heading, Plot plot) {
        JPanel card = ThemeManager.createCard(12);
        card.setLayout(new BorderLayout(0, 6));
        card.add(heading, BorderLayout.NORTH);
        card.add(plot, BorderLayout.CENTER);
        return card;
    }

    private abstract static class Plot extends JPanel {
        final List<Hit> hits = new ArrayList<>();

        Plot(int height) {
            setOpaque(false);
            setPreferredSize(new Dimension(300, height));
            ToolTipManager.sharedInstance().registerComponent(this);
        }

        @Override
        protected final void paintComponent(Graphics original) {
            super.paintComponent(original);
            Graphics2D g = (Graphics2D) original.create();
            hits.clear();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont().deriveFont(12f));
                if (getWidth() > 90 && getHeight() > 45) draw(g);
            } finally {
                g.dispose();
            }
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            for (Hit hit : hits) if (hit.shape().contains(event.getPoint())) return hit.text();
            return null;
        }

        void empty(Graphics2D g) {
            centered(g, "暂无数据", getWidth() / 2, getHeight() / 2, ThemeManager.TEXT_SECONDARY);
        }

        abstract void draw(Graphics2D g);
    }

    private static final class Trend extends Plot {
        private final List<Day> days;

        Trend(List<Day> days) {
            super(210);
            this.days = days;
        }

        @Override
        void draw(Graphics2D g) {
            if (days.isEmpty()) {
                empty(g);
                return;
            }
            int left = 48;
            int width = getWidth() - left - 36;
            int height = getHeight() - 48;
            int top = 12;
            int bottom = top + height;
            double maximum = days.stream().mapToLong(d -> Math.max(d.lost(), Math.max(d.found(), d.returned())))
                    .max().orElse(0);
            long step = Math.max(1, (long) Math.ceil(maximum / 4));
            for (int i = 0; i <= 4; i++) {
                int y = bottom - i * height / 4;
                g.setColor(ThemeManager.BORDER);
                g.drawLine(left, y, left + width, y);
                g.setColor(ThemeManager.TEXT_SECONDARY);
                String label = Long.toString(step * i);
                g.drawString(label, Math.max(0, left - 7 - g.getFontMetrics().stringWidth(label)), y + 4);
            }
            int tickCount = Math.min(Math.max(2, width / 60), days.size());
            for (int i = 0; i < tickCount; i++) {
                int index = tickCount == 1 ? 0 : i * (days.size() - 1) / (tickCount - 1);
                DateTimeFormatter dateFormat = days.size() >= 365 ? DateTimeFormatter.ofPattern("yy-MM") : AXIS_DATE;
                centered(g, dateFormat.format(days.get(index).date()), x(index, left, width), bottom + 20,
                        ThemeManager.TEXT_SECONDARY);
            }
            for (int series = 0; series < SERIES.length; series++) {
                g.setColor(COLORS[series]);
                g.setStroke(series == 2
                        ? new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{7f, 5f}, 0)
                        : new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int previousX = left;
                int previousY = bottom;
                for (int i = 0; i < days.size(); i++) {
                    Day day = days.get(i);
                    long value = switch (series) {
                        case 0 -> day.lost();
                        case 1 -> day.found();
                        default -> day.returned();
                    };
                    int x = x(i, left, width);
                    int y = bottom - (int) Math.round(value * height / (step * 4.0));
                    if (i > 0) g.drawLine(previousX, previousY, x, y);
                    if (days.size() <= 36) g.fillOval(x - 3, y - 3, 6, 6);
                    previousX = x;
                    previousY = y;
                }
            }
            if (maximum == 0) centered(g, "所选区间记录为 0", left + width / 2, top + height / 2,
                    ThemeManager.TEXT_SECONDARY);
        }

        private int x(int index, int left, int width) {
            return days.size() == 1 ? left + width / 2
                    : left + (int) Math.round(index * (double) width / (days.size() - 1));
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            if (days.isEmpty() || getWidth() <= 90 || event.getX() < 48 || event.getX() > getWidth() - 36) return null;
            int index = (int) Math.round((event.getX() - 48.0) * (days.size() - 1) / (getWidth() - 84));
            Day day = days.get(index);
            return day.date() + "  寻物 " + day.lost() + " · 招领 " + day.found() + " · 归还 " + day.returned();
        }
    }

    private static final class Donut extends Plot {
        private final List<Bucket> data;

        Donut(List<Bucket> data) {
            super(176);
            this.data = data;
        }

        @Override
        void draw(Graphics2D g) {
            long total = data.stream().mapToLong(Bucket::count).sum();
            if (total == 0) {
                empty(g);
                return;
            }
            int size = Math.min(getWidth(), getHeight()) - 18;
            int x = (getWidth() - size) / 2;
            int y = (getHeight() - size) / 2;
            double radius = size * .29;
            var hole = new Ellipse2D.Double(getWidth() * .5 - radius, getHeight() * .5 - radius, radius * 2, radius * 2);
            double degrees = 90;
            for (int i = 0; i < data.size(); i++) {
                Bucket row = data.get(i);
                double sweep = 360.0 * row.count() / total;
                Area slice = new Area(new Arc2D.Double(x, y, size, size, degrees, -sweep, Arc2D.PIE));
                slice.subtract(new Area(hole));
                g.setColor(COLORS[i % COLORS.length]);
                g.fill(slice);
                hits.add(new Hit(slice, row.label() + " " + row.count() + " 条"));
                degrees -= sweep;
            }
            g.setFont(g.getFont().deriveFont(Font.BOLD, 18f));
            centered(g, Long.toString(total), getWidth() / 2, getHeight() / 2 + 6, ThemeManager.TEXT_PRIMARY);
        }
    }

    private static final class Bars extends Plot {
        private final List<Bucket> data;

        Bars(List<Bucket> data) {
            super(Math.max(184, data.size() * 25 + 15));
            this.data = data;
        }

        @Override
        void draw(Graphics2D g) {
            long max = data.stream().mapToLong(Bucket::count).max().orElse(0);
            if (max == 0) {
                empty(g);
                return;
            }
            int labelWidth = Math.min(135, getWidth() / 3);
            int barSpace = Math.max(1, getWidth() - labelWidth - 42);
            int stride = Math.min(25, (getHeight() - 12) / data.size());
            for (int i = 0; i < data.size(); i++) {
                Bucket row = data.get(i);
                int y = 8 + stride * i;
                int length = (int) Math.round(row.count() / (double) max * barSpace);
                g.setColor(ThemeManager.TEXT_PRIMARY);
                g.drawString(truncate(row.label(), g.getFontMetrics(), labelWidth - 7), 0, y + 12);
                g.setColor(ThemeManager.SOFT_TEAL);
                g.fillRoundRect(labelWidth, y, barSpace, 13, 5, 5);
                g.setColor(COLORS[0]);
                g.fillRoundRect(labelWidth, y, length, 13, 5, 5);
                g.setColor(ThemeManager.TEXT_PRIMARY);
                g.drawString(Long.toString(row.count()), labelWidth + barSpace + 6, y + 12);
                hits.add(new Hit(new Rectangle(0, y, getWidth(), stride), "统计值  " + row.label() + " " + row.count() + " 条"));
            }
        }
    }

    private static String truncate(String text, FontMetrics metrics, int width) {
        if (metrics.stringWidth(text) <= width) return text;
        int end = text.length();
        while (end > 0 && metrics.stringWidth(text.substring(0, end) + "…") > width) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "…";
    }

    private static void centered(Graphics2D g, String text, int x, int y, Color color) {
        g.setColor(color);
        g.drawString(text, x - g.getFontMetrics().stringWidth(text) / 2, y);
    }

    private record Hit(Shape shape, String text) { }
}
