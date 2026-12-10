package com.findback.ui;

import com.findback.model.ItemStatus;
import com.findback.model.UserStatus;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Function;

abstract class AdminListPanel<T> extends JPanel {
    final JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING, 7, 5));
    final JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 4));
    final JLabel totals = ItemUi.label(" ", 14, true);
    final ItemWorker worker = new ItemWorker();
    private final JLabel feedback = ItemUi.label(" ", 13, false);
    private final JButton previous = UiLayout.button("上一页", ThemeManager.ButtonKind.SECONDARY);
    private final JButton next = UiLayout.button("下一页", ThemeManager.ButtonKind.SECONDARY);
    private final JTable table;
    private final DefaultTableModel model;
    private final Function<T, Object[]> columns;
    private List<T> rows = List.of();
    private int page;

    AdminListPanel(String title, String[] headings, Function<T, Object[]> columns) {
        super(new BorderLayout(0, 8));
        this.columns = columns;
        int gap = ThemeManager.PAGE_SPACE;
        setBorder(BorderFactory.createEmptyBorder(gap, gap, gap, gap));
        setBackground(ThemeManager.BACKGROUND);
        JPanel top = UiLayout.column();
        UiLayout.add(top, ItemUi.label(title, 28, true));
        UiLayout.add(top, totals);
        filters.setOpaque(false);
        UiLayout.add(top, filters);
        add(top, BorderLayout.NORTH);
        model = new DefaultTableModel(headings, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(42);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.getTableHeader().setPreferredSize(new Dimension(0, ThemeManager.FIELD_HEIGHT));
        table.getTableHeader().setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD));
        table.getTableHeader().setBackground(ThemeManager.SOFT_BLUE);
        table.getTableHeader().setForeground(ThemeManager.TEXT_PRIMARY);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.setDefaultRenderer(Object.class, new Cells());
        var hover = new java.awt.event.MouseAdapter() {
            @Override public void mouseMoved(java.awt.event.MouseEvent event) {
                setHoverRow(table.rowAtPoint(event.getPoint()));
            }
            @Override public void mouseExited(java.awt.event.MouseEvent event) { setHoverRow(-1); }
        };
        table.addMouseMotionListener(hover);
        table.addMouseListener(hover);
        table.getSelectionModel().addListSelectionListener(event -> updateActions());
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JPanel tableCard = ThemeManager.createCard(ThemeManager.SPACE_8);
        tableCard.setLayout(new BorderLayout());
        tableCard.add(scroll);
        add(tableCard, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.add(feedback, BorderLayout.NORTH);
        JPanel pagination = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 4));
        pagination.setOpaque(false);
        pagination.add(previous);
        pagination.add(next);
        previous.addActionListener(event -> load(page - 1));
        next.addActionListener(event -> load(page + 1));
        previous.setEnabled(false);
        next.setEnabled(false);
        footer.add(pagination, BorderLayout.WEST);
        actions.setOpaque(false);
        footer.add(actions, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
    }

    abstract Callable<Rows<T>> query(int page);

    final void columnWidths(int... widths) {
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    private void setHoverRow(int row) {
        if (!Integer.valueOf(row).equals(table.getClientProperty("findback.hoverRow"))) {
            table.putClientProperty("findback.hoverRow", row);
            table.repaint();
        }
    }

    void refresh() {
        load(page);
    }

    final void search() {
        load(0);
    }

    private void load(int requested) {
        Callable<Rows<T>> task;
        try {
            task = query(requested);
        } catch (IllegalArgumentException | com.findback.exception.ItemException invalid) {
            error(invalid.getMessage());
            return;
        }
        model.setRowCount(0);
        rows = List.of();
        previous.setEnabled(false);
        next.setEnabled(false);
        status("正在查询…");
        worker.start(task, data -> {
            if (data.rows().isEmpty() && requested > 0) {
                load(requested - 1);
                return;
            }
            page = requested;
            rows = data.rows();
            for (T row : rows) model.addRow(columns.apply(row));
            previous.setEnabled(page > 0);
            next.setEnabled(data.hasNext());
            totals.setText(data.summary());
            status("第 " + (page + 1) + " 页" + (rows.isEmpty() ? " · 没有符合条件的记录" : " · 本页 " + rows.size() + " 条"));
            updateActions();
        }, this::error);
        updateActions();
    }

    final T selected() {
        int index = table.getSelectedRow();
        return index < 0 || index >= rows.size() ? null : rows.get(index);
    }

    void updateActions() { }

    final void status(String text) {
        feedback.setForeground(ThemeManager.TEXT_SECONDARY);
        feedback.setText(text);
    }

    final void error(String text) {
        feedback.setForeground(ThemeManager.ERROR);
        feedback.setText(text);
    }

    final void deactivate() {
        worker.cancel();
    }

    record Rows<T>(List<T> rows, boolean hasNext, String summary) { }

    private static final class Cells extends DefaultTableCellRenderer {
        private final JPanel badgeCell = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 9));
        private final ItemUi.Badge badge = new ItemUi.Badge();

        Cells() {
            badgeCell.add(badge);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused,
                                                       int row, int column) {
            JLabel cell = (JLabel) super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            cell.putClientProperty("html.disable", true);
            if (!focused) cell.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 8));
            if (!selected) {
                boolean hovered = Integer.valueOf(row).equals(table.getClientProperty("findback.hoverRow"));
                cell.setBackground(hovered ? ThemeManager.SOFT_BLUE : row % 2 == 0 ? ThemeManager.CARD : ThemeManager.BACKGROUND);
                cell.setForeground(ThemeManager.TEXT_PRIMARY);
            }
            if (value instanceof ItemStatus state) {
                return status(cell, state, state.getLabel());
            } else if (value instanceof UserStatus state) {
                return status(cell, state, state.getLabel());
            }
            cell.setToolTipText("单元格  " + cell.getText());
            return cell;
        }

        private Component status(JLabel cell, Enum<?> state, String label) {
            badge.apply(label, ItemUi.tone(state));
            badgeCell.setBackground(cell.getBackground());
            badgeCell.setToolTipText(label);
            return badgeCell;
        }
    }
}
