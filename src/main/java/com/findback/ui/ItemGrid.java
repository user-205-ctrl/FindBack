package com.findback.ui;

import com.findback.model.ItemSummary;
import com.findback.service.ItemService;

import javax.swing.JPanel;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

/** 首页和大厅共用网格、卡片和缩略图规则。 */
final class ItemGrid extends JPanel {
    ItemGrid(List<ItemSummary> items, Map<Long, BufferedImage> images, LongConsumer open) {
        GridLayout layout = new GridLayout(0, 3, 12, 12);
        setLayout(layout);
        setOpaque(false);
        for (ItemSummary item : items) {
            add(new ItemCard(item, images.get(item.id()), () -> open.accept(item.id())));
        }
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                int columns = Math.min(3, Math.max(1, (getWidth() + 12) / 252));
                if (layout.getColumns() != columns) {
                    layout.setColumns(columns);
                    revalidate();
                }
                int width = (getWidth() - (columns - 1) * layout.getHgap()) / columns;
                for (java.awt.Component component : getComponents()) {
                    ((ItemCard) component).setCardWidth(width);
                }
            }
        });
    }

    static Map<Long, BufferedImage> thumbnails(ItemService service, List<ItemSummary> items) {
        Map<Long, BufferedImage> images = new HashMap<>();
        for (ItemSummary item : items) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            BufferedImage image = service.thumbnail(item.imagePath());
            if (image != null) {
                images.put(item.id(), image);
            }
        }
        return images;
    }
}
