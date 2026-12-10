package com.findback.ui;

import com.findback.exception.ItemException;
import com.findback.model.ItemCategory;
import com.findback.model.ItemDraft;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.service.ImageStorageService.PreparedImage;
import com.findback.service.ItemService;
import com.findback.service.ItemService.ImageEdit;
import com.findback.service.ItemService.ManagedDetail;
import com.findback.service.UserSession.Account;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;

/** 寻物、招领及编辑复用的双栏表单。 */
public final class ItemPublishPanel extends JPanel {
    private final ItemService service;
    private final Account account;
    private final ItemType type;
    private final ItemWorker worker = new ItemWorker();
    private final JLabel title = ItemUi.label("", 29, true);
    private final JLabel message = ItemUi.label(" ", 13, false);
    private final JLabel pictureStatus = ItemUi.label("支持 JPG、JPEG、PNG，单张不超过 5 MB。", 12, false);
    private final JTextField name = ItemUi.text("物品名称");
    private final JComboBox<ItemCategory> category = ItemUi.categories(true);
    private final JTextField location = ItemUi.text("例如图书馆二楼");
    private final JSpinner day = new JSpinner(new SpinnerDateModel());
    private final JFormattedTextField dateInput;
    private final JTextArea description = ItemUi.area(6);
    private final JTextArea verification = ItemUi.area(4);
    private final JTextArea rejectionText = ItemUi.wrapped("");
    private final JPanel rejectionNotice;
    private final ItemPhoto photo = new ItemPhoto(138);
    private final JButton choose = UiLayout.button("选择图片", ThemeManager.ButtonKind.SECONDARY);
    private final JButton remove = UiLayout.button("移除图片", ThemeManager.ButtonKind.ICON);
    private final JButton submit = UiLayout.button("提交审核", ThemeManager.ButtonKind.PRIMARY);
    private final JButton back = UiLayout.button("返回", ThemeManager.ButtonKind.SECONDARY);
    private final JButton myPosts = UiLayout.button("查看我的发布", ThemeManager.ButtonKind.SECONDARY);
    private final JButton discard = UiLayout.button("放弃草稿", ThemeManager.ButtonKind.DANGER);
    private ManagedDetail editing;
    private PreparedImage image;
    private boolean keepExisting;
    private UUID token;
    private FormState baseline;

    public ItemPublishPanel(ItemService service, Account account, ItemType type,
                            Runnable onBack, Runnable openMyPosts) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        this.type = type;
        JSpinner.DateEditor editor = new JSpinner.DateEditor(day, "yyyy-MM-dd");
        editor.getFormat().setLenient(false);
        day.setEditor(editor);
        dateInput = editor.getTextField();
        ItemUi.explainDate(dateInput);
        dateInput.setFocusLostBehavior(JFormattedTextField.PERSIST);
        day.setPreferredSize(new java.awt.Dimension(130, ThemeManager.FIELD_HEIGHT));
        JPanel page = UiLayout.page();
        UiLayout.add(page, title);
        page.add(Box.createVerticalStrut(7));
        UiLayout.add(page, ItemUi.label("图片可选，其余字段必填。切换页面会保留本次会话的草稿。", 14, false));
        page.add(Box.createVerticalStrut(19));
        rejectionText.setRows(2);
        rejectionText.setForeground(ThemeManager.ERROR);
        rejectionNotice = ItemUi.labelField("上次驳回原因", rejectionText, ItemUi.textPane(rejectionText));
        UiLayout.add(page, rejectionNotice);
        JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
        columns.setOpaque(false);
        columns.add(basics());
        columns.add(pictures());
        columns.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, columns.getPreferredSize().height));
        UiLayout.add(page, columns);
        page.add(Box.createVerticalStrut(12));
        UiLayout.add(page, message);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(myPosts);
        actions.add(discard);
        actions.add(back);
        actions.add(submit);
        UiLayout.add(page, actions);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));

        choose.addActionListener(event -> chooseImage());
        category.addActionListener(event -> photo.setCategory((ItemCategory) category.getSelectedItem()));
        remove.addActionListener(event -> clearImage());
        submit.addActionListener(event -> submit());
        back.addActionListener(event -> {
            if (!worker.busy()) {
                onBack.run();
            }
        });
        discard.addActionListener(event -> {
            if (!worker.busy() && (!hasDraft() || ClaimDialogs.confirm(this, "放弃草稿", "清空尚未提交的表单及图片选择？"))) {
                reset();
            }
        });
        myPosts.addActionListener(event -> openMyPosts.run());
        reset();
    }

    private JPanel basics() {
        JPanel fields = UiLayout.column();
        UiLayout.add(fields, ItemUi.label("基本信息", 18, true));
        fields.add(Box.createVerticalStrut(12));
        addField(fields, "物品名称", name);
        addField(fields, "物品类别", category);
        addField(fields, ItemUi.locationLabel(type), location);
        UiLayout.add(fields, ItemUi.labelField(ItemUi.dateLabel(type), dateInput, day));
        fields.add(Box.createVerticalStrut(10));
        UiLayout.add(fields, ItemUi.labelField("公开描述", description, ItemUi.textPane(description)));
        return card(fields);
    }

    private JPanel pictures() {
        JPanel fields = UiLayout.column();
        UiLayout.add(fields, ItemUi.label("物品图片（可选）", 18, true));
        fields.add(Box.createVerticalStrut(10));
        photo.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, photo.getPreferredSize().height));
        UiLayout.add(fields, photo);
        fields.add(Box.createVerticalStrut(6));
        UiLayout.add(fields, pictureStatus);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        row.setOpaque(false);
        row.add(choose);
        row.add(remove);
        UiLayout.add(fields, row);
        fields.add(Box.createVerticalStrut(9));
        UiLayout.add(fields, ItemUi.labelField("隐藏验证特征", verification, ItemUi.textPane(verification)));
        fields.add(Box.createVerticalStrut(9));
        JTextArea privacy = ItemUi.wrapped(type == ItemType.FOUND
                ? "请填写可核实的隐藏特征，如刻字或划痕位置。公开描述和照片中请勿展示完整证件号码。"
                : "隐藏特征只供本人和审核管理员查看。请避免在公开描述中填写完整证件号码或联系方式。");
        privacy.setRows(2);
        UiLayout.add(fields, privacy);
        return card(fields);
    }

    private static void addField(JPanel panel, String label, javax.swing.JComponent field) {
        UiLayout.add(panel, ItemUi.labelField(label, field));
        panel.add(Box.createVerticalStrut(10));
    }

    private static JPanel card(JPanel content) {
        JPanel card = ThemeManager.createCard(17);
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    public boolean edit(ManagedDetail detail, BufferedImage currentPhoto) {
        if (worker.busy()) {
            return false;
        }
        if (editing != null && editing.item().id() == detail.item().id()) {
            return true;
        }
        if (hasDraft() && !ClaimDialogs.confirm(this, "切换编辑启事", "此表单有未提交的草稿，确定替换当前草稿？")) {
            return false;
        }
        reset();
        editing = detail;
        ItemSummary item = detail.item();
        title.setText("编辑" + type.getLabel() + "启事");
        submit.setText("保存并提交审核");
        name.setText(item.name());
        category.setSelectedItem(item.category());
        location.setText(item.location());
        setDate(item.eventDate());
        description.setText(item.description());
        verification.setText(detail.verificationDetail());
        keepExisting = item.imagePath() != null;
        photo.setImage(currentPhoto);
        if (keepExisting) {
            pictureStatus.setText(currentPhoto == null ? "已有图片无法预览，可重新选择。" : "已保留当前图片。");
        }
        remove.setEnabled(keepExisting);
        if (detail.rejectionReason() != null && !detail.rejectionReason().isBlank()) {
            rejectionText.setText(detail.rejectionReason());
            rejectionText.setCaretPosition(0);
            rejectionNotice.setVisible(true);
            feedback("请按驳回原因修改，保存后会重新送审。", false);
        }
        baseline = state();
        return true;
    }

    private void chooseImage() {
        if (worker.busy()) {
            return;
        }
        JFileChooser dialog = new JFileChooser(Path.of("").toAbsolutePath().toFile());
        dialog.setFileFilter(new FileNameExtensionFilter("图片文件（JPG、JPEG、PNG）", "jpg", "jpeg", "png"));
        dialog.setAcceptAllFileFilterUsed(false);
        if (dialog.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path file = dialog.getSelectedFile().toPath();
        setBusy(true);
        feedback("正在读取图片…", false);
        worker.start(() -> service.prepareImage(file), prepared -> {
            image = prepared;
            keepExisting = false;
            photo.setImage(prepared.preview());
            pictureStatus.setText("图片已就绪，提交后保存。");
            setBusy(false);
            feedback(" ", false);
        }, this::failed);
    }

    private void clearImage() {
        image = null;
        keepExisting = false;
        photo.setImage(null);
        pictureStatus.setText("支持 JPG、JPEG、PNG，单张不超过 5 MB。");
        remove.setEnabled(false);
    }

    private void submit() {
        if (worker.busy()) {
            return;
        }
        try {
            ItemDraft draft = new ItemDraft(name.getText(), (ItemCategory) category.getSelectedItem(),
                    location.getText(), ItemUi.date(dateInput.getText(), ItemUi.dateLabel(type), false),
                    description.getText(), verification.getText());
            ManagedDetail currentEdit = editing;
            PreparedImage currentImage = image;
            ImageEdit imageEdit = new ImageEdit(keepExisting, currentImage);
            UUID submission = token;
            setBusy(true);
            feedback("正在提交审核…", false);
            worker.start(() -> {
                if (currentEdit == null) {
                    service.publish(account, type, draft, currentImage, submission);
                } else {
                    service.edit(account, currentEdit.item().id(), currentEdit.revision(), draft, imageEdit);
                }
                return null;
            }, unused -> {
                reset();
                setBusy(false);
                myPosts.setVisible(true);
                feedback("提交成功，启事正在等待审核。", false);
                Toast.show(this, "已提交审核");
            }, this::failed);
        } catch (ItemException exception) {
            failed(exception.getMessage());
        }
    }

    private void setDate(LocalDate date) {
        day.setValue(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()));
    }

    private void reset() {
        editing = null;
        token = UUID.randomUUID();
        title.setText("发布" + type.getLabel() + "启事");
        submit.setText("提交审核");
        name.setText("");
        category.setSelectedIndex(0);
        location.setText("");
        setDate(LocalDate.now());
        description.setText("");
        verification.setText("");
        clearImage();
        myPosts.setVisible(false);
        rejectionText.setText("");
        rejectionNotice.setVisible(false);
        feedback(" ", false);
        baseline = state();
    }

    private void setBusy(boolean busy) {
        for (javax.swing.JComponent control : java.util.List.of(name, category, location, day, dateInput,
                description, verification, choose, submit, back, myPosts, discard)) {
            control.setEnabled(!busy);
        }
        remove.setEnabled(!busy && (keepExisting || image != null));
    }

    private void failed(String text) {
        setBusy(false);
        feedback(text, true);
    }

    private void feedback(String text, boolean error) {
        message.setText(text);
        message.setForeground(error ? ThemeManager.ERROR : ThemeManager.SUCCESS_TEXT);
    }

    void disposePage() {
        worker.cancel();
        reset();
    }

    boolean hasDraft() {
        return !state().equals(baseline);
    }

    private FormState state() {
        return new FormState(name.getText(), (ItemCategory) category.getSelectedItem(), location.getText(),
                dateInput.getText(), description.getText(), verification.getText(), image, keepExisting);
    }

    private record FormState(String name, ItemCategory category, String location, String date, String description,
                             String verification, PreparedImage image, boolean keepExisting) { }
}
