package com.findback.dao;

import com.findback.model.DateRange;
import com.findback.model.StatisticsData;
import java.util.List;

public interface StatisticsDao {
    StatisticsData read(DateRange range);
    List<StatisticsData.ReturnEntry> recentReturns();
}
