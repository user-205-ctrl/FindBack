package com.findback.ui;

import com.findback.config.AppConfig;
import com.findback.service.UserSession;
import com.findback.ui.IconFactory.Symbol;
import com.findback.ui.NavigationManager.Page;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/** 两种角色共用的侧栏，菜单数据来自导航管理器。 */
public final class SidebarPanel extends JPanel {
    private static final Color MENU_TEXT = new Color(0xD4E1EA);
    private final Map<Page, NavButton> buttons = new EnumMap<>(Page.class);
    private final ButtonGroup selection = new ButtonGroup();
    private final JLabel nickname = ThemeManager.createLabel("", ThemeManager.CARD, 14, Font.BOLD);

    public SidebarPanel(UserSession.Account account, NavigationManager navigation,
                        Consumer<Page> onOpen, Runnable onLogout) {
        super(new BorderLayout(0, 14));
        setPreferredSize(new Dimension(228, 0));
        setBackground(ThemeManager.SIDEBAR);
        setBorder(BorderFactory.createEmptyBorder(17, 13, 14, 13));
        add(brand(), BorderLayout.NORTH);

        JPanel menu = UiLayout.column();
        for (NavigationManager.Group group : navigation.groups()) {
            if (menu.getComponentCount() > 0) {
                menu.add(Box.createVerticalStrut(15));
            }
            JLabel label = ThemeManager.createLabel(group.title(), ThemeManager.SIDEBAR_TEXT, 12, Font.BOLD);
            label.setBorder(BorderFactory.createEmptyBorder(5, 11, 7, 0));
            UiLayout.add(menu, label);
            for (Page page : group.pages()) {
                NavButton button = new NavButton(page);
                button.addActionListener(event -> onOpen.accept(page));
                buttons.put(page, button);
                selection.add(button);
                UiLayout.add(menu, button);
                menu.add(Box.createVerticalStrut(2));
            }
        }
        JScrollPane scroll = UiLayout.scroll(menu, ThemeManager.SIDEBAR);
        scroll.getVerticalScrollBar().putClientProperty("FlatLaf.style",
                "track: #142638; thumb: #426071; width: 9");
        add(scroll, BorderLayout.CENTER);
        add(footer(account, onLogout), BorderLayout.SOUTH);
    }

    private static JPanel brand() {
        JPanel brand = new JPanel(new BorderLayout(10, 0));
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(3, 10, 12, 0));
        brand.add(new JLabel(IconFactory.brand(35)), BorderLayout.WEST);
        brand.add(ThemeManager.createLabel(AppConfig.NAME, ThemeManager.CARD, 23, Font.BOLD), BorderLayout.CENTER);
        return brand;
    }

    private JPanel footer(UserSession.Account account, Runnable onLogout) {
        JPanel profile = new JPanel(new BorderLayout(9, 0));
        profile.setOpaque(false);
        profile.add(UiLayout.iconTile(IconFactory.line(Symbol.USER, 20, ThemeManager.CARD),
                34, ThemeManager.NAV_SELECTED, 34), BorderLayout.WEST);
        JPanel identity = UiLayout.column();
        showNickname(account.nickname());
        UiLayout.add(identity, nickname);
        UiLayout.add(identity, ThemeManager.createLabel(account.role().getLabel() + "身份",
                ThemeManager.SIDEBAR_TEXT, 11, Font.PLAIN));
        profile.add(identity, BorderLayout.CENTER);

        JButton logout = new JButton("退出登录", IconFactory.line(Symbol.LOGOUT, 17, MENU_TEXT));
        logout.putClientProperty("FlatLaf.style", "background: #142638; foreground: #D4E1EA; "
                + "borderColor: #234B56; hoverBackground: #1C3748; pressedBackground: #234B56");
        logout.setHorizontalAlignment(JButton.LEFT);
        logout.addActionListener(event -> onLogout.run());

        JPanel footer = new JPanel(new BorderLayout(0, 10));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.NAV_SELECTED),
                BorderFactory.createEmptyBorder(12, 7, 0, 7)));
        footer.add(profile, BorderLayout.CENTER);
        footer.add(logout, BorderLayout.SOUTH);
        return footer;
    }

    public void select(Page page) {
        NavButton button = buttons.get(page);
        if (button == null) {
            selection.clearSelection();
        } else {
            button.setSelected(true);
        }
    }

    void showNickname(String name) {
        nickname.setText(name);
    }

    void stopAnimations() {
        buttons.values().forEach(button -> button.timer.stop());
    }

    private static final class NavButton extends JToggleButton {
        private static final int HEIGHT = 35;
        private static final double DURATION_NANOS = 160_000_000.0;
        private Color painted = ThemeManager.SIDEBAR;
        private Color start = ThemeManager.SIDEBAR;
        private Color target = ThemeManager.SIDEBAR;
        private long animationStart;
        private final Timer timer = new Timer(16, event -> step());

        NavButton(Page page) {
            super(page.title(), IconFactory.line(page.symbol(), 18, MENU_TEXT));
            setHorizontalAlignment(LEFT);
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setIconTextGap(10);
            setContentAreaFilled(false);
            setBorder(BorderFactory.createEmptyBorder(0, 11, 0, 8));
            setFocusPainted(false);
            setRolloverEnabled(true);
            setForeground(MENU_TEXT);
            setFont(getFont().deriveFont(14f));
            setPreferredSize(new Dimension(160, HEIGHT));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
            getModel().addChangeListener(event -> updateTarget());
            getInputMap(WHEN_FOCUSED).put(javax.swing.KeyStroke.getKeyStroke("ENTER"), "findback.open");
            getActionMap().put("findback.open", new javax.swing.AbstractAction() {
                @Override public void actionPerformed(java.awt.event.ActionEvent event) { doClick(0); }
            });
        }

        private void updateTarget() {
            Color next = isSelected() ? ThemeManager.NAV_SELECTED
                    : getModel().isRollover() ? ThemeManager.NAV_HOVER : ThemeManager.SIDEBAR;
            if (!next.equals(target)) {
                setForeground(isSelected() ? ThemeManager.CARD : MENU_TEXT);
                boolean leavingSelection = target.equals(ThemeManager.NAV_SELECTED) && !isSelected();
                start = painted;
                target = next;
                animationStart = System.nanoTime();
                if (isShowing() && !leavingSelection) {
                    timer.restart();
                } else {
                    timer.stop();
                    painted = target;
                }
                repaint();
            }
        }

        private void step() {
            double progress = Math.min(1d, (System.nanoTime() - animationStart) / DURATION_NANOS);
            painted = new Color(
                    blend(start.getRed(), target.getRed(), progress),
                    blend(start.getGreen(), target.getGreen(), progress),
                    blend(start.getBlue(), target.getBlue(), progress));
            if (progress >= 1d || !isShowing()) {
                painted = target;
                timer.stop();
            }
            repaint();
        }

        private static int blend(int from, int to, double progress) {
            return (int) Math.round(from + (to - from) * progress);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setColor(painted);
                canvas.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                if (isSelected()) {
                    canvas.setColor(ThemeManager.ACCENT);
                    canvas.fillRoundRect(2, 7, 3, getHeight() - 14, 3, 3);
                }
                if (hasFocus()) {
                    canvas.setColor(ThemeManager.SIDEBAR_TEXT);
                    canvas.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
                }
            } finally {
                canvas.dispose();
            }
            super.paintComponent(graphics);
        }
    }
}
