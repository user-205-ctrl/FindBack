package com.findback.ui;

import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 两个首页共用的滚动、载入、重试与任务回收。 */
abstract class DashboardPage<T> extends JPanel {
    private static final Logger LOGGER = Logger.getLogger(DashboardPage.class.getName());
    private final Supplier<T> load;
    private final JPanel slot = new JPanel(new BorderLayout());
    private final JScrollPane scroll;
    private SwingWorker<T, Void> worker;
    private boolean active;
    private boolean resetScroll;

    DashboardPage(JComponent introduction, Supplier<T> load) {
        super(new BorderLayout());
        this.load = load;
        slot.setOpaque(false);
        JPanel body = UiLayout.page();
        UiLayout.add(body, introduction);
        body.add(Box.createVerticalStrut(22));
        UiLayout.add(body, slot);
        scroll = UiLayout.scroll(body, ThemeManager.BACKGROUND);
        add(scroll);
    }

    void activate() {
        active = true;
        resetScroll = true;
        refresh();
    }

    void deactivate() {
        active = false;
        cancelWorker();
    }

    void refresh() {
        if (!active) {
            return;
        }
        cancelWorker();
        show(new EmptyStatePanel(Symbol.CLOCK, "正在加载首页…", "正在读取概览数据。"));
        worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() {
                return load.get();
            }

            @Override
            protected void done() {
                // 刷新、换页或退出后，之前的回调不能再改变页面。
                if (!active || worker != this) {
                    return;
                }
                worker = null;
                try {
                    show(render(get()));
                    if (resetScroll) {
                        resetScroll = false;
                        SwingUtilities.invokeLater(() -> {
                            if (active) scroll.getVerticalScrollBar().setValue(0);
                        });
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showFailure(exception);
                } catch (ExecutionException exception) {
                    showFailure(exception.getCause());
                }
            }
        };
        worker.execute();
    }

    private void cancelWorker() {
        SwingWorker<T, Void> previous = worker;
        worker = null;
        if (previous != null) {
            previous.cancel(true);
        }
    }

    private void showFailure(Throwable cause) {
        LOGGER.log(Level.WARNING, "加载首页数据失败", cause);
        show(new EmptyStatePanel(Symbol.REFRESH, "暂时无法加载首页", "请检查数据库连接或当前账号，然后重试。",
                UiLayout.action("重试", Symbol.REFRESH, this::refresh)));
    }

    private void show(JComponent component) {
        slot.removeAll();
        slot.add(component, BorderLayout.CENTER);
        slot.revalidate();
        slot.repaint();
    }

    protected abstract JComponent render(T data);
}
