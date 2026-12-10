package com.findback.ui;

import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ThemeManagerTest {
    @Test
    void appliesFlatLafAndSharedUiDefaults() throws Exception {
        // 只创建轻量组件，在没有桌面环境时也可验证全局主题。
        SwingUtilities.invokeAndWait(() -> {
            ThemeManager.install();

            assertInstanceOf(FlatLightLaf.class, UIManager.getLookAndFeel());
            assertEquals(new Color(0x0D9488), UIManager.getColor("Button.default.background"));
            assertEquals(ThemeManager.ACCENT, UIManager.getColor("Component.focusColor"));
            assertEquals(12, UIManager.getInt("Button.arc"));
            assertEquals(14, new JLabel().getFont().getSize());
        });
    }
}
