package com.findback.ui;

import com.findback.service.ProfileService;
import com.findback.model.UserRole;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;
import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.function.Consumer;

final class ProfilePanel extends JPanel {
    private final ProfileService service;
    private final Account account;
    private final Consumer<String> nicknameChanged;
    private final ItemWorker worker = new ItemWorker();
    private final JPanel slot = new JPanel(new BorderLayout());

    ProfilePanel(ProfileService service, Account account, Consumer<String> nicknameChanged) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        this.nicknameChanged = nicknameChanged;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label("个人中心", 28, true));
        page.add(Box.createVerticalStrut(12));
        slot.setOpaque(false);
        UiLayout.add(page, slot);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        display(new EmptyStatePanel(Symbol.CLOCK, "正在读取资料", "正在查询本人账号和业务统计。"));
        worker.start(() -> service.load(account), this::showProfile, error -> display(new EmptyStatePanel(
                Symbol.USER, "无法读取个人中心", error, UiLayout.action("重试", Symbol.REFRESH, this::refresh))));
    }

    private void showProfile(ProfileService.View view) {
        JPanel content = UiLayout.column();
        UiLayout.add(content, identity(view));
        content.add(Box.createVerticalStrut(ThemeManager.SPACE_12));
        UiLayout.add(content, overview(view));
        content.add(Box.createVerticalStrut(ThemeManager.SPACE_12));
        UiLayout.add(content, responsive(details(view), security()));
        display(content);
    }

    private static JPanel identity(ProfileService.View view) {
        JPanel card = ThemeManager.createCard(ThemeManager.SPACE_16);
        card.setLayout(new BorderLayout(ThemeManager.SPACE_16, 0));
        JLabel avatar = UiLayout.iconTile(IconFactory.line(Symbol.USER, 32, ThemeManager.SUCCESS_TEXT),
                58, ThemeManager.SOFT_TEAL, 22);
        JPanel icon = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        icon.setOpaque(false);
        icon.add(avatar);
        card.add(icon, BorderLayout.WEST);
        JPanel text = UiLayout.column();
        UiLayout.add(text, ItemUi.shortLabel(view.nickname(), 24, true));
        JPanel tags = new JPanel(new FlowLayout(FlowLayout.LEADING, ThemeManager.SPACE_4, 2));
        tags.setOpaque(false);
        tags.add(ItemUi.tag(view.role().getLabel(), ThemeManager.INK_BLUE, ThemeManager.SOFT_BLUE));
        ItemUi.Tone state = ItemUi.tone(view.status());
        tags.add(ItemUi.tag(view.status().getLabel(), state.ink(), state.fill()));
        UiLayout.add(text, tags);
        UiLayout.add(text, ItemUi.label(view.username() + "  ·  注册时间 " + ClaimDialogs.TIME.format(view.registeredAt()),
                ThemeManager.BODY_SIZE, false));
        card.add(text, BorderLayout.CENTER);
        return card;
    }

    private static JPanel overview(ProfileService.View view) {
        JPanel card = ThemeManager.createCard(ThemeManager.SPACE_16);
        card.setLayout(new BorderLayout(0, ThemeManager.SPACE_8));
        card.add(ItemUi.label("业务概览", ThemeManager.SECTION_SIZE, true), BorderLayout.NORTH);
        JPanel counts = new JPanel(new GridLayout(1, 0, ThemeManager.SPACE_12, 0));
        counts.setOpaque(false);
        var activity = view.activity();
        if (view.role() == UserRole.ADMIN) {
            counts.add(metric("审核启事", activity.itemReviews()));
            counts.add(metric("审核认领", activity.claimReviews()));
        } else {
            counts.add(metric("我的发布", activity.posts()));
            counts.add(metric("我的认领", activity.claims()));
            counts.add(metric("参与归还", activity.returns()));
        }
        card.add(counts, BorderLayout.CENTER);
        return card;
    }

    private static JPanel metric(String label, long value) {
        JPanel cell = new JPanel(new BorderLayout(0, ThemeManager.SPACE_4));
        cell.setBackground(ThemeManager.BACKGROUND);
        cell.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        JLabel count = ItemUi.label(Long.toString(value), 21, true);
        count.getAccessibleContext().setAccessibleName(label + " " + value);
        cell.add(ItemUi.label(label, ThemeManager.CAPTION_SIZE, false), BorderLayout.NORTH);
        cell.add(count, BorderLayout.CENTER);
        return cell;
    }

    private JPanel details(ProfileService.View view) {
        JPanel fields = UiLayout.column();
        UiLayout.add(fields, ItemUi.label("基本资料", ThemeManager.SECTION_SIZE, true));
        fields.add(Box.createVerticalStrut(ThemeManager.SPACE_12));
        JTextField nickname = ItemUi.text("显示昵称");
        nickname.setText(view.nickname());
        JTextField contact = ItemUi.text("电话或电子邮箱，可留空");
        contact.setText(view.contact());
        UiLayout.add(fields, bounded(ItemUi.labelField("昵称", nickname)));
        fields.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
        UiLayout.add(fields, bounded(ItemUi.labelField("联系方式（仅本人）", contact)));
        fields.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
        JLabel feedback = ItemUi.label(" ", 13, false);
        UiLayout.add(fields, feedback);
        JButton save = UiLayout.button("保存资料", ThemeManager.ButtonKind.PRIMARY);
        UiLayout.add(fields, save);
        save.addActionListener(event -> {
            if (worker.busy()) return;
            String name = nickname.getText();
            String value = contact.getText();
            save.setEnabled(false);
            feedback.setText("正在保存…");
            worker.start(() -> {
                service.save(account, name, value);
                return service.load(account);
            }, updated -> {
                nicknameChanged.accept(updated.nickname());
                showProfile(updated);
                Toast.show(this, "资料已保存");
            }, error -> {
                save.setEnabled(true);
                feedback.setForeground(ThemeManager.ERROR);
                feedback.setText(error);
            });
        });
        return card(fields);
    }

    private JPanel security() {
        JPanel fields = UiLayout.column();
        UiLayout.add(fields, ItemUi.label("账号安全", ThemeManager.SECTION_SIZE, true));
        fields.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
        JTextArea tip = ItemUi.wrapped("修改密码时须验证原密码。");
        UiLayout.add(fields, tip);
        fields.add(Box.createVerticalStrut(ThemeManager.SPACE_12));
        UiLayout.add(fields, UiLayout.action("修改密码", Symbol.SHIELD, this::passwordDialog));
        return card(fields);
    }

    private static JPanel card(JPanel content) {
        JPanel card = ThemeManager.createCard(ThemeManager.SPACE_16);
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.NORTH);
        return card;
    }

    private static JComponent bounded(JComponent field) {
        field.setMaximumSize(new Dimension(440, field.getPreferredSize().height));
        return field;
    }

    private static JPanel responsive(JPanel first, JPanel second) {
        GridBagLayout grid = new GridBagLayout();
        JPanel panel = new JPanel(grid) {
            @Override public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        panel.setOpaque(false);
        panel.add(first, profileCell(0, 0));
        panel.add(second, profileCell(0, 1));
        panel.addComponentListener(new java.awt.event.ComponentAdapter() {
            private boolean wide;
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                boolean fits = panel.getWidth() >= 790;
                if (wide != fits) {
                    wide = fits;
                    grid.setConstraints(second, wide ? profileCell(1, 0) : profileCell(0, 1));
                    panel.revalidate();
                }
            }
        });
        return panel;
    }

    private static GridBagConstraints profileCell(int x, int y) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = x;
        cell.gridy = y;
        cell.weightx = 1;
        cell.fill = GridBagConstraints.BOTH;
        cell.insets = new Insets(y == 1 ? ThemeManager.SPACE_12 : 0, x == 1 ? ThemeManager.SPACE_12 : 0, 0, 0);
        return cell;
    }

    private void passwordDialog() {
        WorkflowDialog dialog = new WorkflowDialog(this, "修改密码", 560, 430);
        JPasswordField previous = new JPasswordField();
        JPasswordField next = new JPasswordField();
        JPasswordField confirmation = new JPasswordField();
        var oldEye = ItemUi.passwordToggle(previous);
        var newEye = ItemUi.passwordToggle(next);
        var confirmEye = ItemUi.passwordToggle(confirmation);
        UiLayout.add(dialog.content, ItemUi.labelField("原密码", previous, ItemUi.passwordEntry(previous, oldEye)));
        dialog.content.add(Box.createVerticalStrut(10));
        UiLayout.add(dialog.content, ItemUi.labelField("新密码", next, ItemUi.passwordEntry(next, newEye)));
        dialog.content.add(Box.createVerticalStrut(10));
        UiLayout.add(dialog.content, ItemUi.labelField("确认新密码", confirmation, ItemUi.passwordEntry(confirmation, confirmEye)));
        dialog.action("保存新密码", () -> {
            char[] oldValue = previous.getPassword();
            char[] newValue = next.getPassword();
            char[] repeated = confirmation.getPassword();
            previous.setText("");
            next.setText("");
            confirmation.setText("");
            oldEye.setSelected(false);
            newEye.setSelected(false);
            confirmEye.setSelected(false);
            dialog.perform(() -> {
                try {
                    service.changePassword(account, oldValue, newValue, repeated);
                    return null;
                } finally {
                    Arrays.fill(oldValue, '\0');
                    Arrays.fill(newValue, '\0');
                    Arrays.fill(repeated, '\0');
                }
            }, () -> JOptionPane.showMessageDialog(this, "密码已更新。", "个人中心", JOptionPane.INFORMATION_MESSAGE));
        });
        dialog.show();
    }

    void deactivate() {
        worker.cancel();
    }

    private void display(JPanel body) {
        slot.removeAll();
        slot.add(body);
        slot.revalidate();
        slot.repaint();
    }
}


