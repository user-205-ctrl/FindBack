package com.findback.ui;

import com.findback.exception.ItemException;
import com.findback.model.ItemStatus;
import com.findback.model.ItemType;
import com.findback.model.ClaimStatus;
import com.findback.model.UserRole;
import com.findback.service.UserSession;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JPanel;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FinalInteractionTest {
    @Test
    void returningAndSwitchingPageKeepsDraftUntilSessionEnds() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger returns = new AtomicInteger();
            ItemPublishPanel view = new ItemPublishPanel(null, null, ItemType.LOST, returns::incrementAndGet, () -> {});
            List<Component> children = children(view);
            JLabel label = children.stream().filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .filter(value -> "物品名称".equals(value.getText())).findFirst().orElseThrow();
            JTextField name = (JTextField) label.getLabelFor();
            assertFalse(view.hasDraft());
            name.setText("课后尚未提交的草稿");
            children.stream().filter(JButton.class::isInstance).map(JButton.class::cast)
                    .filter(button -> "返回".equals(button.getText())).findFirst().orElseThrow().doClick(0);
            assertEquals(1, returns.get());
            assertTrue(view.hasDraft());
            assertEquals("课后尚未提交的草稿", name.getText());
            view.disposePage();
            assertFalse(view.hasDraft());
            assertEquals("", name.getText());
        });
    }

    @Test
    void keyboardNavigationUsesOneSelectedSidebarEntry() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SidebarPanel[] panel = new SidebarPanel[1];
            try (NavigationManager nav = new NavigationManager(UserRole.STUDENT, page -> panel[0].select(page))) {
                panel[0] = new SidebarPanel(new UserSession.Account(1, "demo", "演示", UserRole.STUDENT),
                        nav, nav::open, () -> {});
                nav.install(nav.home(), new JPanel());
                nav.install(NavigationManager.Page.LOST_HALL, new JPanel());
                nav.open(nav.home());
                List<JToggleButton> buttons = children(panel[0]).stream().filter(JToggleButton.class::isInstance)
                        .map(JToggleButton.class::cast).toList();
                JToggleButton hall = buttons.stream().filter(button -> "失物大厅".equals(button.getText()))
                        .findFirst().orElseThrow();
                hall.getActionMap().get("findback.open").actionPerformed(null);
                assertEquals(NavigationManager.Page.LOST_HALL, nav.current());
                assertTrue(hall.isSelected());
                assertEquals(1, buttons.stream().filter(JToggleButton::isSelected).count());
                panel[0].stopAnimations();
            }
        });
    }

    @Test
    void passwordEyeKeepsAccessibleStateAndRestoresMask() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPasswordField field = new JPasswordField();
            char mask = field.getEchoChar();
            var eye = ItemUi.passwordToggle(field);
            assertNotNull(eye.getIcon());
            assertEquals("显示密码", eye.getAccessibleContext().getAccessibleName());
            eye.doClick(0);
            assertEquals(0, (int) field.getEchoChar());
            assertEquals("隐藏密码", eye.getAccessibleContext().getAccessibleName());
            eye.setSelected(false);
            assertEquals(mask, field.getEchoChar());
        });
    }

    @Test
    void dateFieldsAndStatusChipsHandleBoundaries() {
        assertEquals(LocalDate.of(2028, 2, 29), ItemUi.date("2028-02-29", "日期", false));
        assertNull(ItemUi.date("", "日期", true));
        assertThrows(ItemException.class, () -> ItemUi.date("2025-02-29", "日期", false));
        assertThrows(ItemException.class, () -> ItemUi.date("0000-12-01", "日期", false));
        assertThrows(ItemException.class, () -> ItemUi.date("+10000-01-01", "日期", false));
        assertEquals(ThemeManager.SOFT_PURPLE, ItemUi.tone(ItemStatus.CLAIM_VERIFYING).fill());
        assertEquals(ThemeManager.SOFT_GREEN, ItemUi.tone(ClaimStatus.RETURNED).fill());
        assertEquals(ThemeManager.SOFT_RED, ItemUi.tone(ItemStatus.REJECTED).fill());
    }

    private static List<Component> children(Container parent) {
        List<Component> result = new ArrayList<>();
        for (Component child : parent.getComponents()) {
            result.add(child);
            if (child instanceof Container group) result.addAll(children(group));
        }
        return result;
    }
}
