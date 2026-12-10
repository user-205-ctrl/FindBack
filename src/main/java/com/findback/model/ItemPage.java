package com.findback.model;

import java.util.List;

public record ItemPage(List<ItemSummary> items, boolean hasNext, long total) {
    public ItemPage {
        items = List.copyOf(items);
    }

    public enum Order {
        NEWEST("最新发布"), OLDEST("最早发布");

        private final String label;

        Order(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
