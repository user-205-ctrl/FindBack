package com.findback.ui;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsConfiguration;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Callable;

final class WorkflowDialog {
    final JPanel content = UiLayout.page();
    private final JDialog dialog;
    private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 8));
    private final JLabel feedback = ItemUi.label(" ", 13, false);
    private final ItemWorker worker = new ItemWorker();

    WorkflowDialog(Component owner, String title, int width, int height) {
        dialog = new JDialog(owner instanceof java.awt.Window window ? window : SwingUtilities.getWindowAncestor(owner),
                title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        UiLayout.escapeToClose(dialog, () -> !worker.busy());
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                worker.cancel();
            }
        });
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(ThemeManager.CARD);
        footer.setBorder(javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.BORDER));
        buttons.setOpaque(false);
        feedback.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, ThemeManager.PAGE_SPACE, 0, 8));
        footer.add(feedback, BorderLayout.NORTH);
        footer.add(buttons, BorderLayout.SOUTH);
        JButton close = UiLayout.action("关闭", IconFactory.Symbol.CLOSE, ThemeManager.ButtonKind.ICON, dialog::dispose);
        buttons.add(close);
        dialog.add(UiLayout.scroll(content, ThemeManager.BACKGROUND), BorderLayout.CENTER);
        dialog.add(footer, BorderLayout.SOUTH);
        GraphicsConfiguration display = owner.getGraphicsConfiguration();
        if (display != null) {
            width = Math.min(width, display.getBounds().width - 36);
            height = Math.min(height, display.getBounds().height - 70);
        }
        dialog.setMinimumSize(new Dimension(Math.min(530, width), Math.min(360, height)));
        dialog.setSize(width, height);
        dialog.setLocationRelativeTo(owner);
    }

    void action(String label, Runnable handler) {
        action(label, ThemeManager.ButtonKind.PRIMARY, handler);
    }

    void action(String label, ThemeManager.ButtonKind kind, Runnable handler) {
        JButton button = UiLayout.button(label, kind);
        button.addActionListener(event -> handler.run());
        buttons.add(button);
        if (kind == ThemeManager.ButtonKind.PRIMARY) dialog.getRootPane().setDefaultButton(button);
    }

    void perform(Callable<?> task, Runnable after) {
        if (worker.busy()) {
            return;
        }
        busy(true);
        feedback.setForeground(ThemeManager.TEXT_SECONDARY);
        feedback.setText("正在保存…");
        worker.start(task, ignored -> {
            dialog.dispose();
            after.run();
        }, error -> {
            busy(false);
            showError(error);
        });
    }

    void showError(String error) {
        feedback.setForeground(ThemeManager.ERROR);
        feedback.setText(error);
    }

    private void busy(boolean busy) {
        dialog.setDefaultCloseOperation(busy ? JDialog.DO_NOTHING_ON_CLOSE : JDialog.DISPOSE_ON_CLOSE);
        for (Component button : buttons.getComponents()) {
            button.setEnabled(!busy);
        }
    }

    void show() {
        dialog.setVisible(true);
    }
}
