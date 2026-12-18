package com.findback.service;

import com.findback.dao.StatisticsDao;
import com.findback.exception.ItemException;
import com.findback.model.DateRange;
import com.findback.model.StatisticsData;
import com.findback.model.UserRole;
import com.findback.util.CsvExport;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

public final class StatisticsService {
    public static final String BASIS = "发布按发布时间，归还按双方最后一次确认时间。归还率按同期公开有效招领计算。";
    /** 自定义区间会逐日生成趋势点，限制跨度避免把数百万天载入内存并在 EDT 上绘制。 */
    public static final int MAX_CUSTOM_DAYS = 3660;
    private final AuthService auth;
    private final StatisticsDao statistics;

    public StatisticsService(AuthService auth, StatisticsDao statistics) {
        this.auth = auth;
        this.statistics = statistics;
    }

    public StatisticsData load(UserSession.Account account, DateRange range) {
        auth.requireActive(account, UserRole.ADMIN);
        validateRange(range);
        StatisticsData result = statistics.read(range);
        auth.requireSession(account);
        return result;
    }

    private static void validateRange(DateRange range) {
        if (range == null) throw new ItemException("统计区间不能为空。");
        if (range.from() == null && range.to() == null) return;
        LocalDate start = range.from() == null ? LocalDate.of(1, 1, 1) : range.from();
        LocalDate end = range.to() == null ? LocalDate.of(9999, 12, 31) : range.to();
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_CUSTOM_DAYS) {
            throw new ItemException("统计区间不能超过 " + MAX_CUSTOM_DAYS + " 天（约 10 年），请缩小日期范围。");
        }
    }

    public List<StatisticsData.ReturnEntry> recentReturns(UserSession.Account account) {
        auth.requireActive(account, UserRole.ADMIN);
        return statistics.recentReturns();
    }

    public static String rate(StatisticsData.Counts counts) {
        return counts.returnRate().isPresent() ? String.format(Locale.ROOT, "%.1f%%", counts.returnRate().getAsDouble())
                : "暂无数据";
    }

    public Path export(UserSession.Account account, DateRange range, Path target, boolean replace) throws IOException {
        StatisticsData data = load(account, range);
        auth.requireActive(account, UserRole.ADMIN);
        return CsvExport.write(target, replace, output -> {
            output.row("统计区间", range.label());
            output.row("口径", BASIS);
            var counts = data.counts();
            output.row("寻物", counts.lost());
            output.row("招领", counts.found());
            output.row("实际归还", counts.returned());
            output.row("待审核信息", counts.pendingItems());
            output.row("待处理认领", counts.pendingClaims());
            output.row("注册用户", counts.users());
            output.row("同期有效招领", counts.validFound());
            output.row("同期有效招领已归还", counts.returnedFromCohort());
            output.row("招领归还率", rate(counts));
            output.row("日期", "寻物发布", "招领发布", "实际归还");
            for (var day : data.days()) output.row(day.date(), day.lost(), day.found(), day.returned());
            output.row("分布类型", "名称", "数量");
            for (var bucket : data.categories()) output.row("类别", bucket.label(), bucket.count());
            for (var bucket : data.locations()) output.row("遗失地点", bucket.label(), bucket.count());
            for (var bucket : data.states()) output.row("当前状态", bucket.label(), bucket.count());
        });
    }
}
