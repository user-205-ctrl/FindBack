package com.findback.ui;

import com.findback.model.UserRole;
import com.findback.service.UserSession;
import com.findback.ui.NavigationManager.Page;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavigationManagerTest {
    @Test
    void configuresSeparateRoleMenusAndAdministratorMessageShortcut() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try (NavigationManager student = new NavigationManager(UserRole.STUDENT, page -> {});
                 NavigationManager admin = new NavigationManager(UserRole.ADMIN, page -> {})) {
                assertEquals(List.of(Page.STUDENT_HOME, Page.LOST_HALL, Page.POST_LOST, Page.POST_FOUND,
                        Page.MATCHES, Page.MY_ITEMS, Page.MY_CLAIMS, Page.MESSAGES, Page.PROFILE),
                        student.groups().stream().flatMap(group -> group.pages().stream()).toList());
                assertEquals(List.of(Page.ADMIN_HOME, Page.ITEM_REVIEW, Page.CLAIM_REVIEW, Page.ITEM_MANAGEMENT,
                        Page.USER_MANAGEMENT, Page.STATISTICS, Page.LOGS, Page.SETTINGS, Page.PROFILE),
                        admin.groups().get(0).pages());
                assertThrows(IllegalArgumentException.class, () -> student.install(Page.ADMIN_HOME, new JPanel()));
                assertThrows(IllegalArgumentException.class, () -> admin.install(Page.POST_LOST, new JPanel()));
                admin.install(Page.MESSAGES, new JPanel());
                assertTrue(admin.open(Page.MESSAGES));
            }
        });
    }

    @Test
    void switchesCardAndSelectedButtonTogether() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Page> changes = new ArrayList<>();
            AtomicReference<SidebarPanel> sidebarRef = new AtomicReference<>();
            try (NavigationManager navigation = new NavigationManager(UserRole.STUDENT, page -> {
                changes.add(page);
                sidebarRef.get().select(page);
            })) {
                JPanel home = new JPanel();
                JPanel hall = new JPanel();
                navigation.install(Page.STUDENT_HOME, home);
                navigation.install(Page.LOST_HALL, hall);
                SidebarPanel sidebar = new SidebarPanel(
                        new UserSession.Account(1, "student", "测试学生", UserRole.STUDENT),
                        navigation, navigation::open, () -> {});
                sidebarRef.set(sidebar);
                assertTrue(navigation.open(Page.STUDENT_HOME));
                assertEquals(List.of("首页概览"), selected(sidebar));
                assertTrue(home.isVisible());
                assertFalse(hall.isVisible());

                buttons(sidebar).stream().filter(button -> button.getText().equals("失物大厅"))
                        .findFirst().orElseThrow().doClick(0);
                assertEquals(List.of("失物大厅"), selected(sidebar));
                assertFalse(home.isVisible());
                assertTrue(hall.isVisible());
                assertTrue(navigation.open(Page.LOST_HALL));
                assertFalse(navigation.open(Page.ADMIN_HOME));
                assertEquals(List.of(Page.STUDENT_HOME, Page.LOST_HALL), changes);
                sidebar.stopAnimations();
            }
        });
    }

    @Test
    void selectsGreetingFromLocalTime() {
        assertEquals("早上好", DashboardPanel.greeting(LocalTime.of(6, 0)));
        assertEquals("上午好", DashboardPanel.greeting(LocalTime.of(10, 0)));
        assertEquals("下午好", DashboardPanel.greeting(LocalTime.of(14, 0)));
        assertEquals("晚上好", DashboardPanel.greeting(LocalTime.of(20, 0)));
        assertEquals("晚上好", DashboardPanel.greeting(LocalTime.MIDNIGHT));
    }

    private static List<String> selected(Container root) {
        return buttons(root).stream().filter(JToggleButton::isSelected).map(JToggleButton::getText).toList();
    }

    private static List<JToggleButton> buttons(Container root) {
        List<JToggleButton> results = new ArrayList<>();
        for (Component item : root.getComponents()) {
            if (item instanceof JToggleButton button) {
                results.add(button);
            } else if (item instanceof Container nested) {
                results.addAll(buttons(nested));
            }
        }
        return results;
    }
}
