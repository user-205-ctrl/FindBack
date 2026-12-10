package com.findback.ui;

import com.findback.config.AppConfig;
import com.findback.service.AuthService;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Rectangle;

/** 认证窗口的表单和布局。事件由 AuthWindow 绑定。 */
final class AuthForms {
    private static final int FORM_WIDTH = 370;
    private static final int ROW_SPACE = 10;

    private AuthForms() {
    }

    static Login login() {
        Form form = new Form("欢迎回来", "使用用户名或学号登录 FindBack。");
        JTextField identifier = input(new JTextField(), "请输入用户名或学号");
        JPasswordField password = input(new JPasswordField(), "请输入密码");
        JToggleButton visibility = ItemUi.passwordToggle(password);
        JPanel passwordRow = ItemUi.passwordEntry(password, visibility);

        JCheckBox remember = new JCheckBox("记住账号");
        remember.setOpaque(false);
        JButton submit = primary("登录");
        JButton register = link("立即注册");

        form.add(field("用户名或学号", identifier, identifier));
        form.space(ThemeManager.FORM_SPACE);
        form.add(field("密码", password, passwordRow));
        form.space(ROW_SPACE);
        form.add(remember);
        form.addFeedback();
        form.add(submit);
        form.space(ROW_SPACE);
        form.add(actions("还没有账号？", register));
        return new Login(form, identifier, password, visibility, remember, submit, register);
    }

    static Registration registration() {
        Form form = new Form("创建账号", "统一使用学生身份注册。");
        JTextField username = input(new JTextField(), "3–20 位字母/数字/_");
        JTextField studentNumber = input(new JTextField(), "4–20 位数字");
        JTextField nickname = input(new JTextField(), "1–30 个字符");
        JTextField contact = input(new JTextField(), "电话或电子邮箱");
        JPasswordField password = input(new JPasswordField(), passwordHint(AuthService.STUDENT_PASSWORD_MIN));
        JPasswordField confirmation = input(new JPasswordField(), "再次输入密码");
        JButton submit = primary("注册");
        JButton back = link("返回登录");
        form.add(pair(field("用户名", username, username), field("学号", studentNumber, studentNumber)));
        form.space(ROW_SPACE);
        form.add(pair(field("昵称", nickname, nickname), field("联系方式（选填）", contact, contact)));
        form.space(ROW_SPACE);
        form.add(pair(field("密码", password, password), field("确认密码", confirmation, confirmation)));
        form.addFeedback();
        form.add(submit);
        form.space(ROW_SPACE);
        form.add(actions("", back));
        return new Registration(form, username, studentNumber, nickname, contact, password, confirmation, submit, back);
    }

    static AdministratorSetup administratorSetup() {
        Form form = new Form("首次设置管理员", "为当前数据库创建管理员账号。");
        JTextField username = input(new JTextField(), "3–20 位字母/数字/_");
        JTextField nickname = input(new JTextField(), "1–30 个字符");
        JPasswordField password = input(new JPasswordField(), passwordHint(AuthService.ADMIN_PASSWORD_MIN));
        JPasswordField confirmation = input(new JPasswordField(), "再次输入密码");
        JButton submit = primary("完成设置");
        form.add(pair(field("管理员用户名", username, username), field("管理员昵称", nickname, nickname)));
        form.space(ThemeManager.FORM_SPACE);
        form.add(pair(field("密码", password, password), field("确认密码", confirmation, confirmation)));
        form.addFeedback();
        form.add(submit);
        return new AdministratorSetup(form, username, nickname, password, confirmation, submit);
    }

    private static String passwordHint(int min) {
        return min + "–" + AuthService.PASSWORD_MAX + " 位";
    }

    private static <T extends JTextField> T input(T field, String hint) {
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, hint);
        field.setPreferredSize(new Dimension(132, ThemeManager.FORM_FIELD_HEIGHT));
        field.setMinimumSize(new Dimension(80, ThemeManager.FORM_FIELD_HEIGHT));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, ThemeManager.FORM_FIELD_HEIGHT));
        return field;
    }

    private static JButton primary(String title) {
        JButton button = new JButton(title);
        button.setFont(button.getFont().deriveFont(Font.BOLD, 15f));
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        button.setPreferredSize(new Dimension(FORM_WIDTH, 44));
        return button;
    }

    private static JButton link(String title) {
        JButton button = new JButton(title);
        button.setForeground(ThemeManager.SUCCESS_TEXT);
        button.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        button.setContentAreaFilled(false);
        return button;
    }

    private static JPanel actions(String prompt, JButton button) {
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(Box.createHorizontalGlue());
        if (!prompt.isEmpty()) {
            row.add(ThemeManager.createLabel(prompt, ThemeManager.TEXT_SECONDARY, 13, Font.PLAIN));
            row.add(Box.createHorizontalStrut(4));
        }
        row.add(button);
        row.add(Box.createHorizontalGlue());
        return row;
    }

    private static JPanel field(String text, JComponent input, JComponent content) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setOpaque(false);
        JLabel label = ThemeManager.createLabel(text, ThemeManager.TEXT_PRIMARY, 14, Font.BOLD);
        label.setLabelFor(input);
        panel.add(label, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private static JPanel pair(JPanel left, JPanel right) {
        JPanel row = new JPanel(new GridLayout(1, 2, 14, 0));
        row.setOpaque(false);
        row.add(left);
        row.add(right);
        return row;
    }

    private static JTextArea textArea(int rows, int columns) {
        JTextArea area = new JTextArea(rows, columns);
        area.setFont(ThemeManager.createLabel("", ThemeManager.TEXT_PRIMARY, 13, Font.PLAIN).getFont());
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(null);
        area.setOpaque(false);
        area.setEditable(false);
        area.setFocusable(false);
        area.setForeground(ThemeManager.TEXT_PRIMARY);
        return area;
    }

    static final class Form {
        private final JPanel body = new JPanel() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(FORM_WIDTH, super.getPreferredSize().height);
            }
        };
        private final JTextArea feedback = textArea(2, 24);
        private final JPanel page = new JPanel(new BorderLayout());

        Form(String title, String description) {
            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            add(ThemeManager.createLabel(title, ThemeManager.TEXT_PRIMARY, 31, Font.BOLD));
            space(8);
            add(ThemeManager.createLabel(description, ThemeManager.TEXT_SECONDARY, 14, Font.PLAIN));
            space(18);

            ScrollContent content = new ScrollContent();
            content.setBackground(ThemeManager.CARD);
            content.setBorder(BorderFactory.createEmptyBorder(14, 24, 10, 24));
            content.add(body, new GridBagConstraints());
            JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(null);
            scroll.setViewportBorder(null);
            scroll.getVerticalScrollBar().setUnitIncrement(18);
            scroll.setFocusable(false);
            page.setBackground(ThemeManager.CARD);
            page.add(scroll, BorderLayout.CENTER);

            JLabel footer = ThemeManager.createLabel("© FindBack · " + AppConfig.UNIVERSITY,
                    ThemeManager.TEXT_SECONDARY, 12, Font.PLAIN);
            footer.setHorizontalAlignment(SwingConstants.CENTER);
            footer.setBorder(BorderFactory.createEmptyBorder(0, 6, 18, 6));
            page.add(footer, BorderLayout.SOUTH);
        }

        private void add(JComponent component) {
            component.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.add(component);
        }

        private void space(int height) {
            body.add(Box.createVerticalStrut(height));
        }

        private void addFeedback() {
            space(5);
            feedback.setMaximumSize(new Dimension(Integer.MAX_VALUE, 37));
            add(feedback);
        }

        JPanel page() {
            return page;
        }

        void showFeedback(String message, Color color) {
            feedback.setForeground(color);
            Color marker = color.equals(ThemeManager.SUCCESS_TEXT) ? ThemeManager.SUCCESS : color;
            feedback.setBorder(message.isEmpty() ? null : BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 2, 0, 0, marker),
                    BorderFactory.createEmptyBorder(0, 7, 0, 0)));
            feedback.setText(message);
        }
    }

    private static final class ScrollContent extends JPanel implements Scrollable {
        ScrollContent() {
            super(new GridBagLayout());
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return visible.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
        }
    }

    record Login(Form form, JTextField identifier, JPasswordField password, JToggleButton visibility,
                 JCheckBox remember, JButton submit, JButton register) {
    }

    record Registration(Form form, JTextField username, JTextField studentNumber, JTextField nickname,
                        JTextField contact, JPasswordField password, JPasswordField confirmation,
                        JButton submit, JButton back) {
    }

    record AdministratorSetup(Form form, JTextField username, JTextField nickname, JPasswordField password,
                              JPasswordField confirmation, JButton submit) {
    }

}
