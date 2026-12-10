package com.findback.ui;

import com.findback.model.UserRole;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.CardLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** 统一维护路由、角色可见范围、选中页和切换动画。 */
public final class NavigationManager implements AutoCloseable {
    public enum Page {
        STUDENT_HOME("首页概览", Symbol.HOME, ""),
        LOST_HALL("失物大厅", Symbol.SEARCH, "浏览校园寻物和招领信息，按需要查找物品。"),
        POST_LOST("发布寻物", Symbol.LOST, "登记遗失物品的名称、地点和时间，帮助他人联系你。"),
        POST_FOUND("发布招领", Symbol.FOUND, "登记拾获物品及领取方式，方便失主核对。"),
        MATCHES("智能匹配", Symbol.MATCH, "根据物品特征、时间和地点查找可能匹配的启事。"),
        MY_ITEMS("我的发布", Symbol.DOCUMENT, "查看本人发布的启事及其处理状态。"),
        MY_CLAIMS("我的认领", Symbol.CLAIM, "查看已提交的认领申请和处理进展。"),
        MESSAGES("消息中心", Symbol.MAIL, "接收审核结果、认领进展和系统通知。"),
        PROFILE("个人中心", Symbol.USER, "查看及维护个人资料。"),
        ADMIN_HOME("管理概览", Symbol.HOME, ""),
        ITEM_REVIEW("信息审核", Symbol.SHIELD, "查看待审核的寻物与招领启事。"),
        CLAIM_REVIEW("认领审核", Symbol.CLAIM, "核实认领申请和提交的物品凭据。"),
        ITEM_MANAGEMENT("物品管理", Symbol.BOX, "查看平台物品记录及处理状态。"),
        USER_MANAGEMENT("用户管理", Symbol.USERS, "查看账号资料和账号状态。"),
        STATISTICS("数据统计", Symbol.CHART, "按时间和物品类别了解校园失物招领情况。"),
        LOGS("操作日志", Symbol.CLOCK, "查看管理操作和处理时间。"),
        SETTINGS("系统设置", Symbol.SETTINGS, "管理应用的系统设置。");

        private final String title;
        private final Symbol symbol;
        private final String description;

        Page(String title, Symbol symbol, String description) {
            this.title = title;
            this.symbol = symbol;
            this.description = description;
        }

        public String title() {
            return title;
        }

        public Symbol symbol() {
            return symbol;
        }

        public String description() {
            return description;
        }
    }

    public record Group(String title, List<Page> pages) {
    }

    private final List<Group> groups;
    private final Set<Page> allowed = EnumSet.noneOf(Page.class);
    private final Set<Page> installed = EnumSet.noneOf(Page.class);
    private final CardLayout layout = new CardLayout();
    private final PageCards cards = new PageCards();
    private final Consumer<Page> onChange;
    private final Page home;
    private Page current;
    private boolean closed;

    public NavigationManager(UserRole role, Consumer<Page> onChange) {
        this.onChange = onChange;
        if (role == UserRole.ADMIN) {
            home = Page.ADMIN_HOME;
            groups = List.of(new Group("管理工作台", List.of(home, Page.ITEM_REVIEW, Page.CLAIM_REVIEW,
                    Page.ITEM_MANAGEMENT, Page.USER_MANAGEMENT, Page.STATISTICS, Page.LOGS, Page.SETTINGS, Page.PROFILE)));
        } else {
            home = Page.STUDENT_HOME;
            groups = List.of(new Group("工作台", List.of(home, Page.LOST_HALL, Page.POST_LOST, Page.POST_FOUND, Page.MATCHES)),
                    new Group("个人空间", List.of(Page.MY_ITEMS, Page.MY_CLAIMS, Page.MESSAGES, Page.PROFILE)));
        }
        groups.forEach(group -> allowed.addAll(group.pages()));
        allowed.add(Page.MESSAGES);
        cards.setLayout(layout);
        cards.setBackground(ThemeManager.BACKGROUND);
    }

    public Page home() {
        return home;
    }

    public Page current() {
        return current;
    }

    public List<Group> groups() {
        return groups;
    }

    public JPanel view() {
        return cards;
    }

    public void install(Page page, JComponent component) {
        if (closed || !allowed.contains(page) || !installed.add(page)) {
            throw new IllegalArgumentException("页面超出角色导航范围或已经登记");
        }
        cards.add(component, page.name());
    }

    public boolean open(Page page) {
        if (closed || !installed.contains(page)) {
            return false;
        }
        if (page != current) {
            boolean animate = current != null && cards.isShowing();
            layout.show(cards, page.name());
            current = page;
            if (animate) {
                cards.fadeIn();
            }
            onChange.accept(page);
        }
        return true;
    }

    @Override
    public void close() {
        closed = true;
        current = null;
        cards.timer.stop();
        cards.removeAll();
    }

    private static final class PageCards extends JPanel {
        private static final double DURATION_NANOS = 170_000_000.0;
        private long start;
        private float opacity = 1f;
        private final Timer timer = new Timer(16, event -> step());

        void fadeIn() {
            start = System.nanoTime();
            opacity = 0.84f;
            timer.restart();
            repaint();
        }

        private void step() {
            double progress = Math.min(1d, (System.nanoTime() - start) / DURATION_NANOS);
            opacity = (float) (0.84d + 0.16d * progress);
            if (progress >= 1d) {
                timer.stop();
            }
            repaint();
        }

        @Override
        protected void paintChildren(Graphics graphics) {
            if (opacity == 1f) {
                super.paintChildren(graphics);
                return;
            }
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                canvas.setComposite(AlphaComposite.SrcOver.derive(opacity));
                super.paintChildren(canvas);
            } finally {
                canvas.dispose();
            }
        }
    }
}
