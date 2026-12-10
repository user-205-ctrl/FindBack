package com.findback.ui;

import com.findback.model.ItemCategory;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** 表单、详情的等比例预览，和列表裁切展示相互独立。 */
final class ItemPhoto extends JPanel {
    private BufferedImage image;
    private IconFactory.Symbol placeholder = IconFactory.Symbol.BOX;

    ItemPhoto(int height) {
        setBackground(ThemeManager.SOFT_BLUE);
        setPreferredSize(new Dimension(240, height));
    }

    void setImage(BufferedImage image) {
        this.image = image;
        repaint();
    }

    void setCategory(ItemCategory category) {
        placeholder = category == null ? IconFactory.Symbol.BOX : ItemCard.categorySymbol(category);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (image == null) {
            var icon = IconFactory.line(placeholder, 40, ThemeManager.INK_BLUE);
            icon.paintIcon(this, graphics, (getWidth() - 40) / 2, (getHeight() - 40) / 2);
            return;
        }
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            double scale = Math.min((double) getWidth() / image.getWidth(), (double) getHeight() / image.getHeight());
            int width = (int) Math.round(image.getWidth() * scale);
            int height = (int) Math.round(image.getHeight() * scale);
            canvas.drawImage(image, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, this);
        } finally {
            canvas.dispose();
        }
    }
}
