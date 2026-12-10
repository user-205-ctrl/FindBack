package com.findback.ui;

import com.findback.service.UserSession;
import com.findback.ui.IconFactory.Symbol;
import com.findback.ui.NavigationManager.Page;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.function.Consumer;

public final class HeaderPanel extends JPanel {
    private final JLabel title = ThemeManager.createLabel("", ThemeManager.TEXT_PRIMARY, 17, Font.BOLD);
    private final JButton refresh;
    private final JButton messages;
    private final JButton profile;

    public HeaderPanel(UserSession.Account account, Consumer<Page> onOpen, Runnable onRefresh) {
        super(new BorderLayout(12, 0));
        setBackground(ThemeManager.CARD);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ThemeManager.BORDER),
                BorderFactory.createEmptyBorder(12, ThemeManager.PAGE_SPACE, 12, ThemeManager.PAGE_SPACE)));
        add(title, BorderLayout.CENTER);

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        tools.setOpaque(false);
        refresh = UiLayout.action("刷新", Symbol.REFRESH, ThemeManager.ButtonKind.ICON, onRefresh);
        messages = UiLayout.action("消息中心", Symbol.MAIL, () -> onOpen.accept(Page.MESSAGES));
        profile = UiLayout.action("", Symbol.USER, () -> onOpen.accept(Page.PROFILE));
        profile.putClientProperty("html.disable", true);
        showNickname(account.nickname());
        tools.add(refresh);
        tools.add(messages);
        tools.add(profile);
        add(tools, BorderLayout.EAST);
    }

    public void display(Page page, boolean canRefresh) {
        title.setText(page.title());
        refresh.setVisible(canRefresh);
    }

    void showUnread(long count) {
        messages.setText(count > 0 ? "消息中心（" + count + " 未读）" : "消息中心");
    }

    void showNickname(String nickname) {
        profile.setText(nickname);
        profile.getAccessibleContext().setAccessibleName("个人中心，" + nickname);
        profile.setPreferredSize(null);
        Dimension natural = profile.getPreferredSize();
        profile.setPreferredSize(new Dimension(Math.min(190, natural.width), natural.height));
    }
}
