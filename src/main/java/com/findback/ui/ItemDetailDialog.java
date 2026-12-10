package com.findback.ui;

import com.findback.model.ItemSummary;
import com.findback.service.ItemService;
import com.findback.service.AdminService;
import com.findback.service.ItemService.ManagedDetail;
import com.findback.service.ItemService.PublicDetail;
import com.findback.service.UserSession.Account;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ImageIcon;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsConfiguration;
import java.awt.GridBagLayout;
import java.awt.GridBagConstraints;
import java.awt.Cursor;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.time.format.DateTimeFormatter;

final class ItemDetailDialog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final JDialog dialog;
    private final JButton close;
    private final JPanel body = UiLayout.column();
    private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));

    private ItemDetailDialog(Component parent, ItemSummary item, String publisherName, BufferedImage image,
                             int preferredHeight) {
        dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "启事详情", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        UiLayout.escapeToClose(dialog, () -> dialog.getDefaultCloseOperation() == JDialog.DISPOSE_ON_CLOSE);
        if (item.name().codePointCount(0, item.name().length()) > 26) {
            JTextArea title = ItemUi.wrapped(item.name());
            title.setRows(2);
            title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 23f));
            title.setForeground(ThemeManager.TEXT_PRIMARY);
            UiLayout.add(body, title);
        } else {
            UiLayout.add(body, ItemUi.label(item.name(), 25, true));
        }
        body.add(Box.createVerticalStrut(5));
        UiLayout.add(body, ItemUi.tags(item.type(), item.status()));

        ItemPhoto photo = new ItemPhoto(360);
        photo.setCategory(item.category());
        photo.setImage(image);
        JPanel gallery = new JPanel(new BorderLayout(0, 6));
        gallery.setOpaque(false);
        gallery.add(photo, BorderLayout.CENTER);
        if (image != null) {
            JButton enlarge = UiLayout.action("放大查看原图", IconFactory.Symbol.IMAGE,
                    ThemeManager.ButtonKind.ICON, () -> zoom(image));
            gallery.add(enlarge, BorderLayout.SOUTH);
            photo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            photo.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    zoom(image);
                }
            });
        }

        addText("物品类别", item.category().getLabel());
        addText(ItemUi.dateLabel(item.type()), item.eventDate().toString());
        addText(ItemUi.locationLabel(item.type()), item.location());
        addText("发布者昵称", publisherName);
        addText("发布时间", TIME.format(item.createdAt()));
        addText("公开描述", item.description());

        JPanel columns = new JPanel(new GridBagLayout());
        columns.setOpaque(false);
        columns.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridy = 0;
        cell.anchor = GridBagConstraints.NORTHWEST;
        cell.fill = GridBagConstraints.HORIZONTAL;
        cell.weighty = 1;
        cell.gridx = 0;
        cell.weightx = 0.43;
        cell.insets = new Insets(0, 0, 0, 15);
        gallery.setMinimumSize(new Dimension(0, 0));
        gallery.setPreferredSize(new Dimension(1, gallery.getPreferredSize().height));
        columns.add(gallery, cell);
        cell.gridx = 1;
        cell.weightx = 0.57;
        cell.insets = new Insets(0, 0, 0, 0);
        // 取实时高度，管理员审核表单加入时仍可向下滚动。
        JPanel fields = new JPanel(new BorderLayout()) {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(1, super.getPreferredSize().height);
            }
        };
        fields.setOpaque(false);
        fields.add(body, BorderLayout.CENTER);
        fields.setMinimumSize(new Dimension(0, 0));
        columns.add(fields, cell);

        buttons.setBackground(ThemeManager.CARD);
        buttons.setBorder(javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.BORDER));
        close = UiLayout.action("关闭详情", IconFactory.Symbol.CLOSE, ThemeManager.ButtonKind.ICON, dialog::dispose);
        buttons.add(close);
        JPanel scrollContent = UiLayout.page();
        scrollContent.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        UiLayout.add(scrollContent, columns);
        dialog.add(UiLayout.scroll(scrollContent, ThemeManager.BACKGROUND), BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        GraphicsConfiguration configuration = parent.getGraphicsConfiguration();
        int width = configuration == null ? 850 : Math.min(850, configuration.getBounds().width - 36);
        int height = configuration == null ? preferredHeight : Math.min(preferredHeight, configuration.getBounds().height - 66);
        dialog.setMinimumSize(new Dimension(Math.min(560, width), Math.min(420, height)));
        dialog.setSize(width, height);
        dialog.setLocationRelativeTo(parent);
    }

    static void openPublic(Component parent, PublicDetail detail, BufferedImage image,
                           java.util.function.Consumer<Component> apply) {
        ItemDetailDialog view = new ItemDetailDialog(parent, detail.item(), detail.publisherName(), image, 515);
        if (apply != null) {
            JButton action = UiLayout.button("申请认领", ThemeManager.ButtonKind.PRIMARY);
            action.addActionListener(event -> apply.accept(view.dialog));
            view.buttons.add(action);
            view.dialog.getRootPane().setDefaultButton(action);
        }
        view.dialog.setVisible(true);
    }

    private void zoom(BufferedImage image) {
        JDialog full = new JDialog(dialog, "物品原图", Dialog.ModalityType.APPLICATION_MODAL);
        full.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        UiLayout.escapeToClose(full, () -> true);
        JLabel label = new JLabel(new ImageIcon(image));
        full.add(new JScrollPane(label), BorderLayout.CENTER);
        JButton close = new JButton("关闭原图");
        close.addActionListener(event -> full.dispose());
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        tools.add(close);
        full.add(tools, BorderLayout.SOUTH);
        var screen = dialog.getGraphicsConfiguration().getBounds();
        full.setSize(Math.min(Math.max(360, image.getWidth() + 26), screen.width - 36),
                Math.min(Math.max(300, image.getHeight() + 80), screen.height - 60));
        full.setLocationRelativeTo(dialog);
        full.setVisible(true);
    }

    static void openManaged(Component parent, ManagedDetail detail, BufferedImage image) {
        ItemDetailDialog view = managed(parent, detail, image);
        view.dialog.setVisible(true);
    }

    static void openAdmin(Component parent, AdminService.ItemDetails data, BufferedImage image,
                          AdminService admin, Account account, Runnable refresh) {
        ItemDetailDialog view = new ItemDetailDialog(parent, data.item(), data.publisherNickname(), image, 660);
        view.addText("发布者账号", data.publisherUsername() + " · " + data.publisherStatus().getLabel());
        String history = data.reviews().stream().map(row -> ClaimDialogs.TIME.format(row.time()) + "  "
                + row.operator() + "  " + row.summary()).collect(java.util.stream.Collectors.joining("\n"));
        view.addText("审核记录", history);
        if (data.metadata().rejectionReason() != null) view.addText("最新驳回原因", data.metadata().rejectionReason());
        if (data.metadata().closureReason() != null) view.addText("管理员关闭原因", data.metadata().closureReason());
        if (data.canClose()) {
            JButton close = UiLayout.button("关闭违规或无效启事", ThemeManager.ButtonKind.DANGER);
            close.addActionListener(event -> {
                WorkflowDialog form = new WorkflowDialog(view.dialog, "关闭启事", 585, 380);
                JTextArea note = ItemUi.area(4);
                UiLayout.add(form.content, ItemUi.labelField("关闭原因（必填）", note, ItemUi.textPane(note)));
                form.action("继续关闭", ThemeManager.ButtonKind.DANGER, () -> {
                    if (ClaimDialogs.confirm(form.content, "确认关闭启事", "关闭后将通知发布者，原始记录会保留。确认关闭？")) {
                        String reason = note.getText();
                        form.perform(() -> {
                            admin.closeItem(account, data.item().id(), data.metadata().revision(), reason);
                            return null;
                        }, () -> {
                            view.dialog.dispose();
                            refresh.run();
                            Toast.show(parent, "启事已关闭");
                        });
                    }
                });
                form.show();
            });
            view.buttons.add(close);
        } else if (data.metadata().hasActiveClaim() || data.item().status() == com.findback.model.ItemStatus.CLAIM_VERIFYING) {
            view.addText("关闭限制", "有认领正在处理。请先在认领审核中按流程处理申请或解除交接锁定。");
        }
        view.dialog.setVisible(true);
    }

    static void openReview(Component parent, ManagedDetail detail, BufferedImage image,
                           ItemService service, Account account, Runnable refresh) {
        ItemDetailDialog view = managed(parent, detail, image);
        view.reviewActions(detail, service, account, refresh);
        view.dialog.setVisible(true);
    }

    private static ItemDetailDialog managed(Component parent, ManagedDetail detail, BufferedImage image) {
        ItemDetailDialog view = new ItemDetailDialog(parent, detail.item(), detail.publisherName(), image, 610);
        view.addText("隐藏验证特征（内部）", detail.verificationDetail());
        if (detail.rejectionReason() != null) {
            view.addText("驳回原因", detail.rejectionReason());
        }
        if (detail.closureReason() != null) {
            view.addText("管理员关闭原因", detail.closureReason());
        }
        return view;
    }

    private void addText(String title, String text) {
        body.add(Box.createVerticalStrut(10));
        UiLayout.add(body, ItemUi.label(title, 14, true));
        JTextArea area = ItemUi.wrapped(text == null || text.isBlank() ? "未填写" : text);
        if (area.getText().length() > 42 || area.getText().contains("\n")) {
            area.setRows(4);
            UiLayout.add(body, ItemUi.textPane(area));
        } else {
            UiLayout.add(body, area);
        }
    }

    private void reviewActions(ManagedDetail detail, ItemService service, Account account, Runnable refresh) {
        ItemWorker worker = new ItemWorker();
        JTextArea reason = ItemUi.area(3);
        JLabel status = ItemUi.label(" ", 13, false);
        body.add(Box.createVerticalStrut(10));
        UiLayout.add(body, ItemUi.labelField("驳回原因（驳回时必填）", reason, ItemUi.textPane(reason)));
        UiLayout.add(body, status);
        JButton accept = UiLayout.button("审核通过", ThemeManager.ButtonKind.PRIMARY);
        JButton reject = UiLayout.button("驳回启事", ThemeManager.ButtonKind.DANGER);
        buttons.add(reject);
        buttons.add(accept);
        java.util.function.Consumer<Boolean> submit = approve -> {
            if (worker.busy()) {
                return;
            }
            String note = reason.getText();
            accept.setEnabled(false);
            reject.setEnabled(false);
            dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
            close.setEnabled(false);
            status.setText("正在保存审核结果…");
            worker.start(() -> {
                service.review(account, detail.item().id(), detail.revision(), approve, note);
                return null;
            }, unused -> {
                dialog.dispose();
                refresh.run();
            }, message -> {
                dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                close.setEnabled(true);
                accept.setEnabled(true);
                reject.setEnabled(true);
                status.setForeground(ThemeManager.ERROR);
                status.setText(message);
            });
        };
        accept.addActionListener(event -> submit.accept(true));
        reject.addActionListener(event -> submit.accept(false));
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                worker.cancel();
            }
        });
    }
}
