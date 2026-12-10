package com.findback.model;

import com.findback.exception.ItemException;
import java.time.LocalDate;

/** 可空端点表示开放区间，日期范围包含两端。 */
public record DateRange(LocalDate from, LocalDate to) {
    public DateRange {
        if (!supported(from) || !supported(to)) {
            throw new ItemException("日期年份须在 0001–9999 之间。");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new ItemException("起始日期不能晚于结束日期。");
        }
    }

    private static boolean supported(LocalDate date) {
        return date == null || (date.getYear() >= 1 && date.getYear() <= 9999);
    }

    public static DateRange all() {
        return new DateRange(null, null);
    }

    public static DateRange recent(int days) {
        LocalDate today = LocalDate.now();
        return new DateRange(today.minusDays(days - 1L), today);
    }

    public String startTime() {
        return from == null ? "0001-01-01" : from.toString();
    }

    public String endTime() {
        return to == null ? "9999-12-31T23:59:59.999999999" : to + "T23:59:59.999999999";
    }

    public String label() {
        return from == null && to == null ? "全部时间" : (from == null ? "最早" : from.toString())
                + " 至 " + (to == null ? "最新" : to);
    }
}
