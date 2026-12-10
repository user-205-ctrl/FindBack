package com.findback.ui;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/** 成功提示不抢键盘焦点。每个窗口只保留一条，并在退出时移除。 */
final class Toast {
    private static final String KEY = "findback.toast";
    private final JRootPane root;
    private final JPanel panel = ThemeManager.createCard(12);
    private final Timer timer = new Timer(2300, event -> close());
    private final ComponentAdapter resize = new ComponentAdapter() {
        @Override public void componentResized(ComponentEvent event) { position(); }
    };

    private Toast(JRootPane root, String message) {
        this.root = root;
        panel.setLayout(new BorderLayout(ThemeManager.SPACE_8, 0));
        panel.add(UiLayout.iconTile(IconFactory.line(IconFactory.Symbol.CHECK, 17, ThemeManager.INK_GREEN),
                24, ThemeManager.SOFT_GREEN, 12), BorderLayout.WEST);
        panel.add(ItemUi.label(message, ThemeManager.BODY_SIZE, true), BorderLayout.CENTER);
        timer.setRepeats(false);
    }

    static void show(Component owner, String message) {
        if (!owner.isShowing()) return;
        JRootPane root = SwingUtilities.getRootPane(owner);
        if (root == null) return;
        dismiss(root);
        Toast toast = new Toast(root, message);
        root.putClientProperty(KEY, toast);
        root.getLayeredPane().add(toast.panel, JLayeredPane.POPUP_LAYER);
        root.getLayeredPane().addComponentListener(toast.resize);
        toast.position();
        toast.timer.start();
    }

    static void dismiss(JComponent owner) {
        JRootPane root = owner instanceof JRootPane pane ? pane : SwingUtilities.getRootPane(owner);
        if (root != null && root.getClientProperty(KEY) instanceof Toast toast) toast.close();
    }

    private void position() {
        var layer = root.getLayeredPane();
        var size = panel.getPreferredSize();
        int margin = ThemeManager.SPACE_16;
        int width = Math.min(size.width, Math.max(1, layer.getWidth() - margin * 2));
        panel.setBounds(layer.getWidth() - width - margin, Math.max(0, layer.getHeight() - size.height - margin),
                width, size.height);
        layer.repaint();
    }

    private void close() {
        timer.stop();
        var layer = root.getLayeredPane();
        layer.removeComponentListener(resize);
        layer.remove(panel);
        if (root.getClientProperty(KEY) == this) root.putClientProperty(KEY, null);
        layer.repaint();
    }
}
