package com.findback.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.OptionalDouble;

public record StatisticsData(DateRange range, Counts counts, List<Day> days, List<Bucket> categories,
                             List<Bucket> locations, List<Bucket> states) {
    public StatisticsData {
        days = List.copyOf(days);
        categories = List.copyOf(categories);
        locations = List.copyOf(locations);
        states = List.copyOf(states);
    }

    public record Counts(long lost, long found, long returned, long pendingItems, long pendingClaims,
                         long users, long validFound, long returnedFromCohort) {
        public OptionalDouble returnRate() {
            return validFound == 0 ? OptionalDouble.empty()
                    : OptionalDouble.of(100.0 * returnedFromCohort / validFound);
        }
    }

    public record Day(LocalDate date, long lost, long found, long returned) { }
    public record Bucket(String label, long count) { }
    public record ReturnEntry(long itemId, String name, String location, LocalDateTime returnedAt) { }
}
