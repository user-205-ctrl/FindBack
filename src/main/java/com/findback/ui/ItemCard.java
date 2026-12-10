package com.findback.ui;

import com.findback.model.ItemCategory;
import com.findback.model.ItemSummary;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JButton;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/** 只接收公开物品投影，图片缺失时显示分类图标。 */
public final class ItemCard extends JPanel {
    private final Preview preview;

    public ItemCard(ItemSummary item, BufferedImage image, Runnable onDetail) {
        super(new BorderLayout());
        setOpaque(false);

        JPanel card = ThemeManager.createHoverCard(11);
        card.setLayout(new BorderLayout(0, 8));
        preview = new Preview(item.category(), image);
        card.add(preview, BorderLayout.NORTH);

        JPanel content = UiLayout.column();
        content.setBorder(BorderFactory.createEmptyBorder(1, 4, 3, 4));
        UiLayout.add(content, ItemUi.tags(item.type(), item.status()));
        content.add(Box.createVerticalStrut(6));
        UiLayout.add(content, ItemUi.shortLabel(item.name(), 16, true));
        content.add(Box.createVerticalStrut(5));
        JLabel location = ItemUi.shortLabel(item.location(), 12, false);
        location.setForeground(ThemeManager.TEXT_SECONDARY);
        location.setIcon(IconFactory.line(Symbol.PIN, 13, ThemeManager.TEXT_SECONDARY));
        UiLayout.add(content, location);
        content.add(Box.createVerticalStrut(3));
        JLabel date = ThemeManager.createLabel(item.eventDate().toString(), ThemeManager.TEXT_SECONDARY,
                12, Font.PLAIN);
        date.setIcon(IconFactory.line(Symbol.CLOCK, 13, ThemeManager.TEXT_SECONDARY));
        JPanel footer = new JPanel(new BorderLayout(3, 0));
        footer.setOpaque(false);
        footer.add(date, BorderLayout.WEST);
        JButton detail = UiLayout.button("查看详情", ThemeManager.ButtonKind.SECONDARY);
        detail.setFont(detail.getFont().deriveFont(12f));
        detail.getAccessibleContext().setAccessibleDescription(item.name());
        detail.addActionListener(event -> onDetail.run());
        footer.add(detail, BorderLayout.EAST);
        UiLayout.add(content, footer);
        card.add(content, BorderLayout.CENTER);
        add(card);
    }

    void setCardWidth(int width) {
        int height = Math.max(90, (width - 22) / 2);
        if (height != preview.getPreferredSize().height) {
            preview.setPreferredSize(new Dimension(160, height));
            preview.revalidate();
        }
    }

    static Symbol categorySymbol(ItemCategory category) {
        return switch (category) {
            case ELECTRONICS -> Symbol.DEVICE;
            case ID_CARDS -> Symbol.ID;
            case STUDY_SUPPLIES -> Symbol.BOOK;
            case DAILY_NECESSITIES -> Symbol.CUP;
            case CLOTHING_ACCESSORIES -> Symbol.CLOTHING;
            case KEYS -> Symbol.KEY;
            case OTHER -> Symbol.BOX;
        };
    }

    private static final class Preview extends JPanel {
        private final BufferedImage image;
        private final Icon placeholder;
        private final Color background;

        Preview(ItemCategory category, BufferedImage image) {
            this.image = image;
            Symbol symbol = categorySymbol(category);
            background = switch (category) {
                case STUDY_SUPPLIES, DAILY_NECESSITIES, KEYS -> ThemeManager.SOFT_AMBER;
                case ELECTRONICS, ID_CARDS -> ThemeManager.SOFT_BLUE;
                default -> ThemeManager.SOFT_TEAL;
            };
            Color ink = background == ThemeManager.SOFT_AMBER ? ThemeManager.INK_AMBER
                    : background == ThemeManager.SOFT_BLUE ? ThemeManager.INK_BLUE : ThemeManager.SUCCESS_TEXT;
            placeholder = IconFactory.line(symbol, 38, ink);
            setOpaque(false);
            setPreferredSize(new Dimension(160, 104));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            try {
                int width = getWidth();
                int height = getHeight();
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                RoundRectangle2D bounds = new RoundRectangle2D.Double(0, 0, width, height, 12, 12);
                canvas.setColor(background);
                canvas.fill(bounds);
                if (image == null) {
                    placeholder.paintIcon(this, canvas, (width - placeholder.getIconWidth()) / 2,
                            (height - placeholder.getIconHeight()) / 2);
                } else {
                    canvas.clip(bounds);
                    canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    double fit = Math.min((double) width / image.getWidth(), (double) height / image.getHeight());
                    double fill = Math.max((double) width / image.getWidth(), (double) height / image.getHeight());
                    // 保留细长照片的上下文，宽高接近卡片的照片使用居中裁剪。
                    double scale = Math.min(fill, fit * 1.18);
                    int scaledWidth = (int) Math.ceil(image.getWidth() * scale);
                    int scaledHeight = (int) Math.ceil(image.getHeight() * scale);
                    canvas.drawImage(image, (width - scaledWidth) / 2, (height - scaledHeight) / 2,
                            scaledWidth, scaledHeight, this);
                }
            } finally {
                canvas.dispose();
            }
        }
    }
}
