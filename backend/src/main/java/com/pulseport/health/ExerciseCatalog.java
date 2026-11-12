package com.pulseport.health;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The exercise catalogue (D91), read once and kept in memory: about 60 rows that change only with a
 * migration. Matches the free-text names of plan exercises case-insensitively by name or alias,
 * ignoring punctuation and a plural "s".
 */
@Component
@RequiredArgsConstructor
public class ExerciseCatalog {

    private final ExerciseRepository repository;
    private volatile Map<Long, Exercise> byId;
    private volatile Map<String, Exercise> byKey;

    /** Every exercise, active or not (old sessions may name a retired one), by id. */
    @Transactional(readOnly = true)
    public Map<Long, Exercise> all() {
        if (byId == null) load();
        return byId;
    }

    /** Active exercises training the part (main or second part), or all active ones, by name. */
    public List<Exercise> active(BodyPart bodyPart) {
        return all().values().stream().filter(e -> Boolean.TRUE.equals(e.getActive()))
                .filter(e -> bodyPart == null || e.getBodyPart() == bodyPart || e.getSecondaryPart() == bodyPart)
                .sorted(Comparator.comparing(Exercise::getName)).toList();
    }

    /** The active catalogue exercise a plan exercise name stands for, if any. */
    public Optional<Exercise> match(String name) {
        all();
        if (name == null) return Optional.empty();
        String key = key(name);
        Exercise e = byKey.get(key);
        if (e == null && key.endsWith("s")) e = byKey.get(key.substring(0, key.length() - 1));
        return Optional.ofNullable(e);
    }

    private synchronized void load() {
        if (byId != null) return;
        Map<Long, Exercise> ids = new LinkedHashMap<>();
        Map<String, Exercise> keys = new HashMap<>();
        for (Exercise e : repository.findAll()) {
            ids.put(e.getId(), e);
            if (!Boolean.TRUE.equals(e.getActive())) continue;
            put(keys, e.getName(), e);
            if (e.getAliases() != null) {
                for (String alias : e.getAliases().split("[|]")) put(keys, alias, e);
            }
        }
        byKey = keys;
        byId = ids;
    }

    private static void put(Map<String, Exercise> keys, String name, Exercise e) {
        String key = key(name);
        if (key.isEmpty()) return;
        keys.putIfAbsent(key, e);
        if (key.endsWith("s")) keys.putIfAbsent(key.substring(0, key.length() - 1), e);
    }

    /** Lower case, every run of characters other than a-z and 0-9 as one space. */
    static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
