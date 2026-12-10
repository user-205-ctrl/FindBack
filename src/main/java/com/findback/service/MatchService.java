package com.findback.service;

import com.findback.config.MatchConfig;
import com.findback.dao.ItemDao;
import com.findback.dao.sqlite.SQLiteSettingsDao;
import com.findback.exception.ItemException;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.MatchResult;
import com.findback.model.MatchThresholds;
import com.findback.model.UserRole;
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class MatchService {
    private static final Comparator<MatchResult> ORDER = Comparator.comparingDouble(MatchResult::score).reversed()
            .thenComparing(Comparator.comparing((MatchResult result) -> result.item().createdAt()).reversed())
            .thenComparing(Comparator.comparingLong((MatchResult result) -> result.item().id()).reversed());

    private final AuthService auth;
    private final ItemDao items;
    private final DatabaseUtil database;
    private final MatchStrategy strategy;
    private final SQLiteSettingsDao settings = new SQLiteSettingsDao();

    public MatchService(AuthService auth, ItemDao items, DatabaseUtil database, MatchStrategy strategy) {
        this.auth = auth;
        this.items = items;
        this.database = database;
        this.strategy = strategy;
    }

    public List<ItemSummary> sources(Account account) {
        auth.requireActive(account, UserRole.STUDENT);
        return items.findByPublisherId(account.id(), ItemStatus.PUBLISHED);
    }

    public List<MatchResult> recommend(Account account, long id) {
        return recommend(account, id, false);
    }

    public List<MatchResult> recommend(Account account, long id, boolean relaxed) {
        return recommendation(account, id, relaxed).results();
    }

    public Sources loadSources(Account account) {
        return new Sources(sources(account), database.inTransaction(settings::read));
    }

    public Recommendation recommendation(Account account, long id, boolean relaxed) {
        auth.requireActive(account, UserRole.STUDENT);
        Recommendation result = database.inTransaction(connection -> {
            ItemSummary source = items.findSummary(connection, id, true)
                    .filter(item -> item.publisherId() == account.id() && item.status() == ItemStatus.PUBLISHED)
                    .orElseThrow(() -> new ItemException("请选择本人仍处于已发布状态的启事。"));
            MatchThresholds thresholds = settings.read(connection);
            int threshold = relaxed ? thresholds.relaxed() : thresholds.normal();
            return new Recommendation(match(connection, source, threshold, MatchConfig.RESULT_LIMIT), thresholds);
        });
        auth.requireSession(account);
        return result;
    }

    List<MatchResult> highMatches(Connection connection, ItemSummary source) throws java.sql.SQLException {
        return match(connection, source, settings.read(connection).high(), Long.MAX_VALUE);
    }

    public record Sources(List<ItemSummary> items, MatchThresholds thresholds) { }
    public record Recommendation(List<MatchResult> results, MatchThresholds thresholds) { }

    private List<MatchResult> match(Connection connection, ItemSummary source, int threshold, long limit) {
        return items.findMatchCandidates(connection, source).stream()
                .map(candidate -> strategy.score(source, candidate))
                .flatMap(Optional::stream)
                .filter(result -> strategy.hasRelevantContent(source, result))
                .filter(result -> result.score() >= threshold)
                .sorted(ORDER)
                .limit(limit)
                .toList();
    }
}
