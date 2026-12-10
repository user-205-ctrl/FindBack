package com.findback.service;

import com.findback.config.MatchConfig;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.MatchResult;

import java.text.Normalizer;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WeightedMatchStrategy implements MatchStrategy {
    private static final Pattern FLOOR = Pattern.compile(
            "(地下|负)?第?([0-9]{1,3}|[零〇一二两三四五六七八九十]{1,3})(?:楼(?!栋)|层|f(?![a-z0-9]))");
    private static final List<String> NAME_TERMS = aliasOrder(MatchConfig.NAME_ALIASES);
    private static final List<String> PLACE_TERMS = aliasOrder(MatchConfig.PLACE_ALIASES);

    @Override
    public Optional<MatchResult> score(ItemSummary source, ItemSummary candidate) {
        if (source.type() == candidate.type() || source.publisherId() == candidate.publisherId()
                || source.status() != ItemStatus.PUBLISHED || candidate.status() != ItemStatus.PUBLISHED) {
            return Optional.empty();
        }
        ItemSummary lost = source.type() == ItemType.LOST ? source : candidate;
        ItemSummary found = source.type() == ItemType.FOUND ? source : candidate;
        long days = ChronoUnit.DAYS.between(lost.eventDate(), found.eventDate());
        if (days < -MatchConfig.EARLY_PICKUP_TOLERANCE) {
            return Optional.empty();
        }

        List<String> reasons = new ArrayList<>();
        double name = nameScore(source.name(), candidate.name(), reasons);
        boolean sameCategory = source.category() == candidate.category();
        double category = sameCategory ? 100 : MatchConfig.CATEGORY_MISMATCH_SCORE;
        reasons.add(sameCategory ? "物品类别相同" : "类别不同，类别分已降低");
        double location = placeScore(source.location(), candidate.location(), reasons);
        double time = MatchConfig.timeScore(days);
        if (days < 0) {
            reasons.add("拾取日期早于遗失日期 " + Math.abs(days) + " 天，时间分已降低，请核对日期");
        } else if (days == 0) {
            reasons.add("遗失与拾取在同一天");
        } else {
            reasons.add("拾取晚于遗失 " + days + " 天");
        }
        double description = similarity(normalize(source.description()), normalize(candidate.description()));
        if (description > 0) {
            reasons.add("公开描述有重合文字");
        }
        double score = (name * MatchConfig.NAME_WEIGHT + category * MatchConfig.CATEGORY_WEIGHT
                + location * MatchConfig.LOCATION_WEIGHT + time * MatchConfig.TIME_WEIGHT
                + description * MatchConfig.DESCRIPTION_WEIGHT) / 100;
        return Optional.of(new MatchResult(candidate, score, name, category, location, time, description, reasons));
    }

    @Override
    public boolean hasRelevantContent(ItemSummary source, MatchResult result) {
        if (source.category() == result.item().category()) {
            return result.nameScore() >= MatchConfig.CONTENT_NAME_MIN
                    || hasDescriptionEvidence(source, result, MatchConfig.CONTENT_DESCRIPTION_MIN);
        }
        return result.nameScore() >= MatchConfig.MISMATCH_NAME_STRONG
                || (result.nameScore() >= MatchConfig.MISMATCH_NAME_WITH_DESCRIPTION
                && hasDescriptionEvidence(source, result, MatchConfig.MISMATCH_DESCRIPTION_MIN));
    }

    private static boolean hasDescriptionEvidence(ItemSummary source, MatchResult result, int threshold) {
        return result.descriptionScore() >= threshold && meaningfulDescription(source.description())
                && meaningfulDescription(result.item().description());
    }

    private static boolean meaningfulDescription(String description) {
        int[] points = normalize(description).codePoints().toArray();
        return points.length >= MatchConfig.DESCRIPTION_EVIDENCE_LENGTH
                && Arrays.stream(points).distinct().limit(MatchConfig.DESCRIPTION_DISTINCT_MIN).count()
                >= MatchConfig.DESCRIPTION_DISTINCT_MIN;
    }

    private static double nameScore(String left, String right, List<String> reasons) {
        String first = normalize(left);
        String second = normalize(right);
        if (first.isEmpty() || second.isEmpty()) {
            return 0;
        }
        if (first.equals(second)) {
            reasons.add("名称相同");
            return 100;
        }
        String a = applyAliases(first, MatchConfig.NAME_ALIASES, NAME_TERMS);
        String b = applyAliases(second, MatchConfig.NAME_ALIASES, NAME_TERMS);
        boolean usedAlias = !a.equals(first) || !b.equals(second);
        if (a.equals(b)) {
            reasons.add("名称经校园常用同义词归一后相同");
            return 100;
        }
        String shorter = length(a) <= length(b) ? a : b;
        if (containsMeaningfulText(a, b) && !MatchConfig.GENERIC_NAMES.contains(shorter)
                && shorter.codePoints().anyMatch(Character::isLetter)) {
            reasons.add(usedAlias ? "归一同义词后，较短物品名称完整出现在较长名称中"
                    : "较短的物品名称完整出现在较长名称中");
            return MatchConfig.NAME_CONTAINMENT_SCORE;
        }
        double score = similarity(a, b) * MatchConfig.NAME_BIGRAM_SHARE
                + editSimilarity(a, b) * (1 - MatchConfig.NAME_BIGRAM_SHARE);
        if (score > 0) {
            reasons.add("物品名称有相同或相近的字符");
        }
        return score;
    }

    private static double placeScore(String left, String right, List<String> reasons) {
        String first = normalize(left);
        String second = normalize(right);
        String firstAlias = applyAliases(first, MatchConfig.PLACE_ALIASES, PLACE_TERMS);
        String secondAlias = applyAliases(second, MatchConfig.PLACE_ALIASES, PLACE_TERMS);
        boolean usedAlias = !first.equals(firstAlias) || !second.equals(secondAlias);
        Place a = parsePlace(firstAlias);
        Place b = parsePlace(secondAlias);
        if (!a.floors().isEmpty() && !b.floors().isEmpty() && Collections.disjoint(a.floors(), b.floors())) {
            reasons.add("地点填写了不同楼层，地点分已降低");
            return Math.min(MatchConfig.DIFFERENT_FLOOR_MAX, similarity(a.text(), b.text()));
        }
        if (containsMeaningfulText(a.text(), b.text())) {
            reasons.add(usedAlias ? "地点统一别名后有范围包含关系" : "地点有范围包含关系");
            return MatchConfig.PLACE_CONTAINMENT_SCORE;
        }
        double score = similarity(a.text(), b.text());
        if (score == 100 && a.text().equals(b.text())) {
            reasons.add(usedAlias ? "地点经校园常用别名归一后相同" : "地点相同");
        } else if (score > 0) {
            reasons.add("地点文字相似");
        }
        return score;
    }

    private static List<String> aliasOrder(Map<String, String> aliases) {
        // 固定替换顺序，较长的词优先，便于增加重叠别名。
        return aliases.keySet().stream()
                .sorted(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    private static String applyAliases(String value, Map<String, String> aliases, List<String> terms) {
        for (String term : terms) {
            value = value.replace(term, aliases.get(term));
        }
        return value;
    }

    private static Place parsePlace(String value) {
        Matcher matcher = FLOOR.matcher(value);
        Set<Integer> floors = new HashSet<>();
        StringBuilder text = new StringBuilder();
        while (matcher.find()) {
            int level = floorNumber(matcher.group(2));
            if (matcher.group(1) != null) {
                level = -level;
            }
            floors.add(level);
            matcher.appendReplacement(text, (level < 0 ? "负" + -level : level) + "楼");
        }
        matcher.appendTail(text);
        return new Place(text.toString(), floors);
    }

    private static int floorNumber(String digits) {
        if (digits.charAt(0) >= '0' && digits.charAt(0) <= '9') {
            return Integer.parseInt(digits);
        }
        String chinese = digits.replace('两', '二').replace('〇', '零');
        String numerals = "零一二三四五六七八九";
        int ten = chinese.indexOf('十');
        if (ten < 0) {
            int value = 0;
            for (int i = 0; i < chinese.length(); i++) {
                value = value * 10 + numerals.indexOf(chinese.charAt(i));
            }
            return value;
        }
        int tens = ten == 0 ? 1 : numerals.indexOf(chinese.charAt(ten - 1));
        int units = ten == chinese.length() - 1 ? 0 : numerals.indexOf(chinese.charAt(ten + 1));
        return tens * 10 + Math.max(0, units);
    }

    private static boolean containsMeaningfulText(String first, String second) {
        return !first.equals(second) && Math.min(length(first), length(second)) >= MatchConfig.CONTAINMENT_MIN_LENGTH
                && (first.contains(second) || second.contains(first));
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(normalized.length());
        normalized.codePoints().filter(Character::isLetterOrDigit).forEach(result::appendCodePoint);
        return result.toString();
    }

    static double similarity(String first, String second) {
        if (first.isEmpty() || second.isEmpty()) {
            return 0;
        }
        if (first.equals(second)) {
            return 100;
        }
        Set<String> firstPairs = bigrams(first);
        Set<String> secondPairs = bigrams(second);
        int firstSize = firstPairs.size();
        firstPairs.retainAll(secondPairs);
        int intersection = firstPairs.size();
        int union = firstSize + secondPairs.size() - intersection;
        return union == 0 ? 0 : 100.0 * intersection / union;
    }

    private static int length(String value) {
        return value.codePointCount(0, value.length());
    }

    private static Set<String> bigrams(String value) {
        int[] points = value.codePoints().toArray();
        Set<String> result = new HashSet<>();
        for (int i = 0; i + 1 < points.length; i++) {
            result.add(new String(points, i, 2));
        }
        return result;
    }

    /** 两行动态规划，计算把一个名称改成另一个名称的最少编辑次数。 */
    static double editSimilarity(String first, String second) {
        int[] a = first.codePoints().toArray();
        int[] b = second.codePoints().toArray();
        if (a.length == 0 || b.length == 0) {
            return 0;
        }
        int[] previous = new int[b.length + 1];
        int[] current = new int[b.length + 1];
        for (int j = 0; j <= b.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length; i++) {
            current[0] = i;
            for (int j = 1; j <= b.length; j++) {
                int substitution = previous[j - 1] + (a[i - 1] == b[j - 1] ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j] + 1, current[j - 1] + 1));
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return 100.0 * (Math.max(a.length, b.length) - previous[b.length]) / Math.max(a.length, b.length);
    }

    private record Place(String text, Set<Integer> floors) {
    }
}
