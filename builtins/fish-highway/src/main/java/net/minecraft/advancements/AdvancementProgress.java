package net.minecraft.advancements;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;

public class AdvancementProgress implements Comparable<AdvancementProgress> {
    private static final DateTimeFormatter OBTAINED_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT);
    private static final Codec<Instant> OBTAINED_TIME_CODEC = Codec.STRING.xmap(s -> Instant.from(OBTAINED_TIME_FORMAT.parse(s)),
            instant -> OBTAINED_TIME_FORMAT.format(instant.atZone(ZoneId.systemDefault())));
    private static final Codec<Map<String, CriterionProgress>> CRITERIA_CODEC = Codec.unboundedMap(Codec.STRING, OBTAINED_TIME_CODEC)
        .xmap(
            map -> map.entrySet().stream().collect(Collectors.toMap(Entry::getKey, e -> new CriterionProgress(e.getValue()))),
            map -> map.entrySet()
                .stream()
                .filter(e -> e.getValue().isDone())
                .collect(Collectors.toMap(Entry::getKey, e -> Objects.requireNonNull(e.getValue().getObtained())))
        );
    public static final Codec<AdvancementProgress> CODEC = RecordCodecBuilder.create(
        i -> i.group(
                CRITERIA_CODEC.optionalFieldOf("criteria", Map.of()).forGetter(a -> a.criteria),
                Codec.BOOL.optionalFieldOf("done", true).forGetter(AdvancementProgress::isDone)
            )
            .apply(i, (criteria, done) -> new AdvancementProgress(new HashMap<>(criteria)))
    );

    private final Map<String, CriterionProgress> criteria;
    private AdvancementRequirements requirements = AdvancementRequirements.EMPTY;

    private AdvancementProgress(Map<String, CriterionProgress> criteria) {
        this.criteria = criteria;
    }

    public AdvancementProgress() {
        this.criteria = new HashMap<>();
    }

    public void update(AdvancementRequirements requirements) {
        Set<String> names = requirements.names();
        this.criteria.entrySet().removeIf(entry -> !names.contains(entry.getKey()));

        for (String name : names) {
            this.criteria.putIfAbsent(name, new CriterionProgress());
        }

        this.requirements = requirements;
    }

    public boolean isDone() {
        return this.requirements.test(this::isCriterionDone);
    }

    public boolean hasProgress() {
        for (CriterionProgress progress : this.criteria.values()) {
            if (progress.isDone()) {
                return true;
            }
        }

        return false;
    }

    public boolean grantProgress(String name) {
        CriterionProgress progress = this.criteria.get(name);
        if (progress != null && !progress.isDone()) {
            progress.grant();
            return true;
        } else {
            return false;
        }
    }

    public boolean revokeProgress(String name) {
        CriterionProgress progress = this.criteria.get(name);
        if (progress != null && progress.isDone()) {
            progress.revoke();
            return true;
        } else {
            return false;
        }
    }

    @Override
    public String toString() {
        return "AdvancementProgress{criteria=" + this.criteria + ", requirements=" + this.requirements + "}";
    }

    public CriterionProgress getCriterion(String id) {
        return this.criteria.get(id);
    }

    private boolean isCriterionDone(String criterion) {
        CriterionProgress progress = this.getCriterion(criterion);
        return progress != null && progress.isDone();
    }

    public float getPercent() {
        if (this.criteria.isEmpty()) {
            return 0.0F;
        }

        float total = this.requirements.size();
        float complete = this.countCompletedRequirements();
        return complete / total;
    }

    public Component getProgressText() {
        if (this.criteria.isEmpty()) {
            return null;
        }

        int total = this.requirements.size();
        if (total <= 1) {
            return null;
        }

        int complete = this.countCompletedRequirements();
        return Component.translatable("advancements.progress", complete, total);
    }

    private int countCompletedRequirements() {
        return this.requirements.count(this::isCriterionDone);
    }

    public Iterable<String> getRemainingCriteria() {
        List<String> remaining = new ArrayList<>();

        for (Entry<String, CriterionProgress> entry : this.criteria.entrySet()) {
            if (!entry.getValue().isDone()) {
                remaining.add(entry.getKey());
            }
        }

        return remaining;
    }

    public Iterable<String> getCompletedCriteria() {
        List<String> completed = new ArrayList<>();

        for (Entry<String, CriterionProgress> entry : this.criteria.entrySet()) {
            if (entry.getValue().isDone()) {
                completed.add(entry.getKey());
            }
        }

        return completed;
    }

    public Instant getFirstProgressDate() {
        return this.criteria.values().stream().map(CriterionProgress::getObtained).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
    }

    public int compareTo(AdvancementProgress o) {
        Instant ourSmallestDate = this.getFirstProgressDate();
        Instant theirSmallestDate = o.getFirstProgressDate();
        if (ourSmallestDate == null && theirSmallestDate != null) {
            return 1;
        } else if (ourSmallestDate != null && theirSmallestDate == null) {
            return -1;
        } else {
            return ourSmallestDate == null && theirSmallestDate == null ? 0 : ourSmallestDate.compareTo(theirSmallestDate);
        }
    }
}
