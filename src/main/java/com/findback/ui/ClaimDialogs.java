package com.findback.ui;

import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.model.ItemSummary;
import com.findback.service.ClaimService;
import com.findback.service.ClaimService.ClaimView;
import com.findback.service.ClaimService.ReviewDetail;
import com.findback.service.ItemService;
import com.findback.service.UserSession.Account;

import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.GridLayout;
import java.time.format.DateTimeFormatter;
import java.util.List;

final class ClaimDialogs {
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private ClaimDialogs() {
    }

    static void apply(Component owner, ClaimService service, Account account, ItemSummary target,
                      List<ItemSummary> posts, Long preferredLost, Runnable changed) {
        WorkflowDialog form = new WorkflowDialog(owner, "提交认领申请", 630, 475);
        UiLayout.add(form.content, ItemUi.label(target.name(), 21, true));
        LinkOption[] choices = new LinkOption[posts.size() + 1];
        choices[0] = new LinkOption(null, "无关联启事");
        for (int i = 0; i < posts.size(); i++) {
            ItemSummary item = posts.get(i);
            choices[i + 1] = new LinkOption(item.id(), item.name() + " · " + item.eventDate());
        }
        JComboBox<LinkOption> linked = ItemUi.combo(choices, false, LinkOption::name);
        for (int i = 1; i < choices.length; i++) {
            if (choices[i].id().equals(preferredLost)) {
                linked.setSelectedIndex(i);
                break;
            }
        }
        form.content.add(Box.createVerticalStrut(12));
        UiLayout.add(form.content, ItemUi.labelField("关联我的寻物启事（可选）", linked));
        JTextArea proof = ItemUi.area(6);
        proof.setName("claim-proof");
        form.content.add(Box.createVerticalStrut(12));
        UiLayout.add(form.content, ItemUi.labelField("认领理由及物品独有特征", proof, ItemUi.textPane(proof)));
        form.content.add(Box.createVerticalStrut(8));
        JTextArea hint = ItemUi.wrapped("可说明刻字、磨损位置或内袋物品。证明仅供本人及审核管理员查看。请勿填写完整证件号码、密码等信息。");
        hint.setRows(2);
        UiLayout.add(form.content, hint);
        form.action("提交申请", () -> {
            String evidence = proof.getText();
            LinkOption option = (LinkOption) linked.getSelectedItem();
            form.perform(() -> service.apply(account, target.id(), option.id(), evidence), changed);
        });
        form.show();
    }

    static void personal(Component owner, ClaimView detail) {
        WorkflowDialog dialog = new WorkflowDialog(owner, "认领详情", 635, 505);
        addIdentity(dialog.content, detail);
        addText(dialog.content, "我的认领证明", detail.claim().getEvidence(), 5);
        addText(dialog.content, "审核意见", detail.claim().getReviewNote(), 3);
        UiLayout.add(dialog.content, progress(detail.claim()));
        if (detail.claim().getStatus() == ClaimStatus.APPROVED) {
            UiLayout.add(dialog.content, ItemUi.label(confirmation(detail.claim()), 13, false));
        }
        dialog.show();
    }

    static void review(Component owner, ClaimService service, Account account, ReviewDetail detail, Runnable changed) {
        WorkflowDialog dialog = new WorkflowDialog(owner, "核实认领申请", 820, 640);
        ClaimView view = detail.view();
        ClaimRequest claim = view.claim();
        addIdentity(dialog.content, view);
        JPanel comparison = new JPanel(new GridLayout(1, 2, 10, 0));
        comparison.setOpaque(false);
        JPanel hidden = ThemeManager.createCard(10);
        hidden.setLayout(new java.awt.BorderLayout());
        String feature = detail.hiddenFeature();
        if (!ItemService.hasVerificationFeature(feature)) {
            feature = "历史启事缺少可核实的隐藏特征。请通过其他有效证明人工核实。";
        }
        hidden.add(readField("发布者留存的隐藏特征", feature, 5));
        JPanel evidence = ThemeManager.createCard(10);
        evidence.setLayout(new java.awt.BorderLayout());
        evidence.add(readField("申请人提交的认领证明", claim.getEvidence(), 5));
        comparison.add(hidden);
        comparison.add(evidence);
        dialog.content.add(Box.createVerticalStrut(9));
        UiLayout.add(dialog.content, comparison);
        ItemSummary linked = detail.linkedLost();
        addText(dialog.content, "关联寻物启事", linked == null ? "未关联"
                : linked.name() + " · " + linked.status().getLabel() + " · " + linked.eventDate() + " · "
                + linked.location() + "\n" + linked.description(), 3);
        if (claim.getStatus() == ClaimStatus.PENDING_REVIEW || claim.getStatus() == ClaimStatus.APPROVED) {
            addReviewActions(dialog, service, account, claim, changed);
        } else {
            addText(dialog.content, "审核意见", claim.getReviewNote(), 3);
        }
        dialog.show();
    }

    private static void addReviewActions(WorkflowDialog dialog, ClaimService service, Account account,
                                         ClaimRequest claim, Runnable changed) {
        boolean pending = claim.getStatus() == ClaimStatus.PENDING_REVIEW;
        if (!pending) {
            addText(dialog.content, "原审核意见", claim.getReviewNote(), 2);
            UiLayout.add(dialog.content, ItemUi.label(confirmation(claim), 13, false));
        }
        JTextArea note = ItemUi.area(3);
        note.setName("claim-review-note");
        dialog.content.add(Box.createVerticalStrut(8));
        UiLayout.add(dialog.content, ItemUi.labelField(pending ? "审核意见（必填）" : "解除锁定原因（必填）",
                note, ItemUi.textPane(note)));
        if (!pending) {
            dialog.action("解除交接锁定", ThemeManager.ButtonKind.DANGER, () -> {
                String text = note.getText();
                dialog.perform(() -> {
                    service.release(account, claim.getId(), text);
                    return null;
                }, changed);
            });
            return;
        }
        JCheckBox verified = new JCheckBox("我已人工核实物品归属");
        UiLayout.add(dialog.content, verified);
        dialog.action("驳回申请", ThemeManager.ButtonKind.DANGER,
                () -> submitReview(dialog, service, account, claim, false, note.getText(), changed));
        dialog.action("审核通过", () -> {
            if (!verified.isSelected()) {
                dialog.showError("请先核实证明并确认物品归属。");
                return;
            }
            submitReview(dialog, service, account, claim, true, note.getText(), changed);
        });
    }

    private static void submitReview(WorkflowDialog dialog, ClaimService service, Account account, ClaimRequest claim,
                                     boolean approve, String note, Runnable changed) {
        dialog.perform(() -> {
            service.review(account, claim.getId(), approve, note);
            return null;
        }, changed);
    }

    static boolean confirm(Component owner, String action, String prompt) {
        return JOptionPane.showConfirmDialog(owner, prompt, action, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    static String confirmation(ClaimRequest claim) {
        return "认领者：" + confirmation(claim.getApplicantConfirmedAt()) + " · 发布者："
                + confirmation(claim.getPublisherConfirmedAt());
    }

    static String confirmation(java.time.LocalDateTime time) {
        return time == null ? "待确认" : "已确认";
    }

    static JPanel progress(ClaimRequest claim) {
        JPanel steps = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 4, 3));
        steps.setOpaque(false);
        int position = switch (claim.getStatus()) {
            case PENDING_REVIEW -> 0;
            case APPROVED -> 2;
            case RETURNED -> 3;
            case REJECTED, WITHDRAWN -> -1;
        };
        if (position < 0) {
            return steps;
        }
        List<String> names = List.of("提交申请", "审核通过", "等待交接", "归还完成");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                steps.add(ItemUi.label("→", 12, false));
            }
            var ink = i < position ? ThemeManager.SUCCESS_TEXT : i == position ? ThemeManager.CARD
                    : ThemeManager.TEXT_SECONDARY;
            var fill = i < position ? ThemeManager.SOFT_TEAL : i == position ? ThemeManager.SUCCESS_TEXT
                    : ThemeManager.BACKGROUND;
            steps.add(ItemUi.tag(names.get(i), ink, fill));
        }
        return steps;
    }

    static JLabel statusTag(ClaimStatus status) {
        return ItemUi.statusTag(status);
    }

    private static void addIdentity(JPanel panel, ClaimView detail) {
        String date = TIME.format(detail.claim().getCreatedAt());
        UiLayout.add(panel, ItemUi.label(detail.itemName(), 21, true));
        UiLayout.add(panel, ItemUi.label("认领 #" + detail.claim().getId() + " · " + date, 13, false));
        UiLayout.add(panel, statusTag(detail.claim().getStatus()));
        ItemSummary item = detail.item();
        if (item != null) {
            JTextArea metadata = ItemUi.wrapped(item.category().getLabel() + " · 拾取于 " + item.eventDate()
                    + " · " + item.location() + " · " + item.status().getLabel());
            metadata.setRows(2);
            UiLayout.add(panel, metadata);
        }
    }

    private static void addText(JPanel panel, String title, String content, int rows) {
        panel.add(Box.createVerticalStrut(8));
        UiLayout.add(panel, readField(title, content, rows));
    }

    private static JPanel readField(String title, String content, int rows) {
        JTextArea value = ItemUi.wrapped(content == null || content.isBlank() ? "—" : content);
        value.setRows(rows);
        return ItemUi.labelField(title, value, ItemUi.textPane(value));
    }

    private record LinkOption(Long id, String name) {
    }
}
