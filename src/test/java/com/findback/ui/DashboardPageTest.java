package com.findback.ui;

import com.findback.exception.DataAccessException;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardPageTest {
    @Test
    void displaysRetryAfterReadFailureAndLoadsWhenRetried() throws Exception {
        CountDownLatch rendered = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();
        DashboardPage<String> page = new DashboardPage<>(new JPanel(), () -> {
            if (attempts.incrementAndGet() == 1) {
                throw new DataAccessException("测试注入读取故障", new SQLException("测试故障"));
            }
            return "已重新读取";
        }) {
            @Override
            protected JComponent render(String data) {
                assertEquals("已重新读取", data);
                rendered.countDown();
                return new JLabel(data);
            }
        };
        try {
            SwingUtilities.invokeAndWait(page::activate);
            AtomicBoolean clicked = new AtomicBoolean();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!clicked.get() && System.nanoTime() < deadline) {
                SwingUtilities.invokeAndWait(() -> {
                    JButton button = findRetry(page);
                    if (button != null) {
                        button.doClick(0);
                        clicked.set(true);
                    }
                });
                if (!clicked.get()) {
                    Thread.sleep(15);
                }
            }
            assertTrue(clicked.get(), "读取失败后应提供重试按钮");
            assertTrue(rendered.await(5, TimeUnit.SECONDS));
        } finally {
            SwingUtilities.invokeAndWait(page::deactivate);
        }
    }

    private static JButton findRetry(Container panel) {
        for (Component child : panel.getComponents()) {
            if (child instanceof JButton button && button.getText().equals("重试")) {
                return button;
            }
            if (child instanceof Container nested) {
                JButton found = findRetry(nested);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void refreshingReplacesInFlightWorkWithoutRenderingStaleData() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch finalRender = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<String> seen = new ArrayList<>();
        AtomicInteger requests = new AtomicInteger();
        DashboardPage<String> page = new DashboardPage<>(new JPanel(), () -> {
            if (requests.incrementAndGet() == 1) {
                firstStarted.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
                return "已过期";
            }
            return "最新结果";
        }) {
            @Override
            protected JComponent render(String data) {
                seen.add(data);
                finalRender.countDown();
                return new JLabel(data);
            }
        };
        try {
            SwingUtilities.invokeAndWait(page::activate);
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(page::refresh);
            release.countDown();
            assertTrue(finalRender.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> assertEquals(List.of("最新结果"), seen));
        } finally {
            release.countDown();
            SwingUtilities.invokeAndWait(page::deactivate);
        }
    }
}
