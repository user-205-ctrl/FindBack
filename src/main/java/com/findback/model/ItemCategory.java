package com.findback.model;

/** 物品分类。 */
public enum ItemCategory {
    ELECTRONICS("电子产品"),
    ID_CARDS("证件卡片"),
    STUDY_SUPPLIES("学习用品"),
    DAILY_NECESSITIES("生活用品"),
    CLOTHING_ACCESSORIES("衣物饰品"),
    KEYS("钥匙"),
    OTHER("其他物品");

    private final String label;

    ItemCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
