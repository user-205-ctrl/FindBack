package com.findback.ui;

import com.findback.config.AppConfig;
import com.findback.model.DashboardData;
import com.findback.service.DashboardService;
import com.findback.service.ItemService;
import com.findback.service.UserSession;
import com.findback.ui.IconFactory.Symbol;
import com.findback.ui.NavigationManager.Page;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalTime;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

public final class DashboardPanel extends DashboardPage<DashboardPanel.View> {
    private final Consumer<Page> navigate;
    private final LongConsumer openDetail;

    public DashboardPanel(UserSession.Account account, DashboardService service, ItemService items,
                          Consumer<Page> navigate, LongConsumer openDetail) {
        super(introduction(account, navigate), () -> {
            DashboardData.Student data = service.loadStudent(account);
            return new View(data, ItemGrid.thumbnails(items, data.recentItems()));
        });
        this.navigate = navigate;
        this.openDetail = openDetail;
    }

    private static JPanel introduction(UserSession.Account account, Consumer<Page> navigate) {
        JPanel header = UiLayout.column();
        String greeting = greeting(LocalTime.now()) + "，" + account.nickname();
        int size = greeting.codePointCount(0, greeting.length()) > 24 ? 20 : 30;
        UiLayout.add(header, ThemeManager.createLabel(greeting, ThemeManager.TEXT_PRIMARY, size, Font.BOLD));
        header.add(Box.createVerticalStrut(6));
        UiLayout.add(header, ThemeManager.createLabel("每一次归还，都是校园中的一份善意。",
                ThemeManager.TEXT_SECONDARY, 14, Font.PLAIN));
        header.add(Box.createVerticalStrut(18));
        UiLayout.add(header, banner(navigate));
        return header;
    }

    static String greeting(LocalTime time) {
        int hour = time.getHour();
        if (hour < 5 || hour >= 18) {
            return "晚上好";
        }
        if (hour < 9) {
            return "早上好";
        }
        return hour < 12 ? "上午好" : "下午好";
    }

    private static JPanel banner(Consumer<Page> navigate) {
        Banner banner = new Banner();
        banner.setLayout(new BorderLayout());
        banner.setOpaque(false);
        banner.setBorder(BorderFactory.createEmptyBorder(17, 24, 17, 24));
        JPanel text = UiLayout.column();
        UiLayout.add(text, ThemeManager.createLabel("找回遗失的美好。", ThemeManager.CARD, 29, Font.BOLD));
        text.add(Box.createVerticalStrut(4));
        UiLayout.add(text, ThemeManager.createLabel(AppConfig.DESIGN_MOTTO, new Color(0xEDF9F8), 14, Font.PLAIN));
        text.add(Box.createVerticalStrut(11));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
        JButton lost = UiLayout.action("发布寻物", Symbol.LOST, () -> navigate.accept(Page.POST_LOST));
        lost.putClientProperty("FlatLaf.style", "background: #FFFFFF; foreground: #0F766E; "
                + "borderColor: #FFFFFF; hoverBackground: #E6F5F2; pressedBackground: #D4EDE8");
        JButton found = new JButton("发布招领", IconFactory.line(Symbol.FOUND, 17, ThemeManager.CARD));
        found.putClientProperty("FlatLaf.style", "background: #146B63; foreground: #FFFFFF; "
                + "borderColor: #80C9BE; hoverBackground: #155D57; pressedBackground: #174E48");
        found.addActionListener(event -> navigate.accept(Page.POST_FOUND));
        buttons.add(lost);
        buttons.add(found);
        UiLayout.add(text, buttons);
        banner.add(text, BorderLayout.CENTER);
        return banner;
    }

    @Override
    protected JComponent render(View view) {
        DashboardData.Student data = view.data();
        JPanel body = UiLayout.column();
        UiLayout.add(body, ThemeManager.createLabel("数据概览", ThemeManager.TEXT_PRIMARY, 19, Font.BOLD));
        body.add(Box.createVerticalStrut(9));
        JPanel stats = new JPanel(new GridLayout(1, 3, 12, 0));
        stats.setOpaque(false);
        stats.add(new StatCard("待找回", data.openLost(), "尚未完成的公开寻物", Symbol.LOST,
                ThemeManager.SOFT_AMBER, ThemeManager.INK_AMBER));
        stats.add(new StatCard("待认领", data.claimableFound(), "开放认领的招领", Symbol.FOUND,
                ThemeManager.SOFT_BLUE, ThemeManager.INK_BLUE));
        stats.add(new StatCard("已找回", data.returned(), "归还完成，按物品计", Symbol.CHECK,
                ThemeManager.SOFT_TEAL, ThemeManager.SUCCESS_TEXT));
        UiLayout.add(body, stats);
        body.add(Box.createVerticalStrut(19));
        UiLayout.add(body, ThemeManager.createLabel("最新失物招领", ThemeManager.TEXT_PRIMARY, 22, Font.BOLD));
        body.add(Box.createVerticalStrut(9));

        if (data.recentItems().isEmpty()) {
            UiLayout.add(body, new EmptyStatePanel(Symbol.SEARCH, "暂时还没有失物招领信息。",
                    "发布第一条信息，让校园中的善意开始传递。",
                    UiLayout.action("发布寻物", Symbol.LOST, () -> navigate.accept(Page.POST_LOST)),
                    UiLayout.action("发布招领", Symbol.FOUND, () -> navigate.accept(Page.POST_FOUND))));
        } else {
            UiLayout.add(body, new ItemGrid(view.data().recentItems(), view.images(), openDetail));
        }
        return body;
    }

    record View(DashboardData.Student data, Map<Long, BufferedImage> images) {
    }

    private static final class Banner extends JPanel {
        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                int width = getWidth();
                int height = getHeight();
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                RoundRectangle2D shape = new RoundRectangle2D.Double(0, 0, width, height, 24, 24);
                canvas.clip(shape);
                canvas.setPaint(new GradientPaint(0, 0, new Color(0x10776E), width, height, ThemeManager.ACCENT));
                canvas.fill(shape);

                double center = width - 133d;
                canvas.setColor(new Color(0x34D9FAF3, true));
                for (int ring = 62; ring <= 180; ring += 25) {
                    canvas.draw(new Ellipse2D.Double(center - ring, height - 43d - ring, ring * 2d, ring * 2d));
                }
                canvas.setColor(new Color(0x99DCF7F0, true));
                canvas.fill(new Ellipse2D.Double(center - 30, 24, 7, 7));
                canvas.fill(new Ellipse2D.Double(center + 65, height - 70d, 10, 10));
                IconFactory.line(Symbol.PIN, 67, new Color(0xB2DCF7F0, true))
                        .paintIcon(this, canvas, width - 168, 28);
            } finally {
                canvas.dispose();
            }
        }
    }
}
