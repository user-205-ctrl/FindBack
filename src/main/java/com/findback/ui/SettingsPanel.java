package com.findback.ui;

import com.findback.config.MatchConfig;
import com.findback.service.SettingsService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;
import javax.swing.*;
import java.awt.*;

final class SettingsPanel extends JPanel {
    private final SettingsService service;
    private final Account account;
    private final ItemWorker worker = new ItemWorker();
    private final JPanel slot = new JPanel(new BorderLayout());

    SettingsPanel(SettingsService service, Account account) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label("系统设置", 28, true));
        page.add(Box.createVerticalStrut(12));
        slot.setOpaque(false);
        UiLayout.add(page, slot);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        showBody(new EmptyStatePanel(Symbol.CLOCK, "正在读取设置", "正在读取当前配置。"));
        worker.start(() -> service.load(account), this::settings, error -> showBody(new EmptyStatePanel(
                Symbol.SETTINGS, "无法读取设置", error, UiLayout.action("重试", Symbol.REFRESH, this::refresh))));
    }

    private void settings(SettingsService.View view) {
        JPanel wrapper = UiLayout.column();
        JPanel meta = ThemeManager.createCard(16);
        meta.setLayout(new BorderLayout());
        JPanel context = UiLayout.column();
        UiLayout.add(context, ItemUi.label(view.name() + " · " + view.version(), 20, true));
        UiLayout.add(context, ItemUi.label("Java 运行环境  " + view.javaVersion(), 14, false));
        addText(context, "数据库位置", view.database().toString());
        addText(context, "图片目录", view.images().toString());
        meta.add(context);
        UiLayout.add(wrapper, meta);
        wrapper.add(Box.createVerticalStrut(12));

        JPanel formCard = ThemeManager.createCard(16);
        formCard.setLayout(new BorderLayout());
        JPanel form = UiLayout.column();
        UiLayout.add(form, ItemUi.label("智能匹配规则", 19, true));
        UiLayout.add(form, ItemUi.label("名称 %d%% · 类别 %d%% · 地点 %d%% · 时间 %d%% · 描述 %d%%".formatted(
                MatchConfig.NAME_WEIGHT, MatchConfig.CATEGORY_WEIGHT, MatchConfig.LOCATION_WEIGHT,
                MatchConfig.TIME_WEIGHT, MatchConfig.DESCRIPTION_WEIGHT), 14, false));
        addText(form, "候选范围", "只匹配其他启用学生已公开的相反类型启事。兼顾名称和地点别名及文字相关性。"
                + "拾取早于遗失日期最多 " + MatchConfig.EARLY_PICKUP_TOLERANCE + " 天时扣减时间分。");
        JSpinner normal = new JSpinner(new SpinnerNumberModel(view.thresholds().normal(), 1, 100, 1));
        JSpinner high = new JSpinner(new SpinnerNumberModel(view.thresholds().high(), 1, 100, 1));
        JPanel controls = new JPanel(new GridLayout(1, 2, 10, 0));
        controls.setOpaque(false);
        controls.add(ItemUi.labelField("普通推荐阈值（分）", normal));
        controls.add(ItemUi.labelField("高度匹配阈值（分）", high));
        form.add(Box.createVerticalStrut(10));
        UiLayout.add(form, controls);
        JLabel feedback = ItemUi.label(" ", 13, false);
        UiLayout.add(form, feedback);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        actions.setOpaque(false);
        JButton save = new JButton("保存匹配阈值");
        JButton reset = new JButton("恢复默认匹配参数");
        save.addActionListener(event -> {
            try {
                normal.commitEdit();
                high.commitEdit();
            } catch (java.text.ParseException invalid) {
                feedback.setText("请输入 1–100 的整数。");
                return;
            }
            int ordinaryValue = (Integer) normal.getValue();
            int highValue = (Integer) high.getValue();
            run(() -> service.save(account, ordinaryValue, highValue), feedback);
        });
        reset.addActionListener(event -> {
            if (ClaimDialogs.confirm(this, "恢复默认匹配参数", "确认恢复第六阶段的默认阈值？")) {
                run(() -> service.reset(account), feedback);
            }
        });
        actions.add(save);
        actions.add(reset);
        UiLayout.add(form, actions);
        formCard.add(form);
        UiLayout.add(wrapper, formCard);
        showBody(wrapper);
    }

    private void run(Runnable action, JLabel feedback) {
        if (worker.busy()) return;
        feedback.setForeground(ThemeManager.TEXT_SECONDARY);
        feedback.setText("正在保存…");
        worker.start(() -> {
            action.run();
            return service.load(account);
        }, this::settings, error -> {
            feedback.setForeground(ThemeManager.ERROR);
            feedback.setText(error);
        });
    }

    private static void addText(JPanel target, String title, String value) {
        JTextArea text = ItemUi.wrapped(value);
        text.setWrapStyleWord(false);
        text.setFocusable(true);
        text.setRows(2);
        UiLayout.add(target, ItemUi.labelField(title, text));
    }

    void deactivate() {
        worker.cancel();
    }

    private void showBody(JPanel content) {
        slot.removeAll();
        slot.add(content);
        slot.revalidate();
        slot.repaint();
    }
}
