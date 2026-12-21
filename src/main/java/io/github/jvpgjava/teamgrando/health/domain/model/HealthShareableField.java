package io.github.jvpgjava.teamgrando.health.domain.model;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public enum HealthShareableField {
    WEIGHT_KG,
    HEIGHT_CM,
    BODY_FAT_PCT,
    LEAN_MASS_KG,
    WAIST_CM;

    public static String toCsv(Set<HealthShareableField> fields) {
        if (fields == null || fields.isEmpty()) {
            return null;
        }
        return fields.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    public static Set<HealthShareableField> fromCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        EnumSet<HealthShareableField> result = EnumSet.noneOf(HealthShareableField.class);
        for (String token : csv.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                result.add(HealthShareableField.valueOf(trimmed));
            }
        }
        return Set.copyOf(result);
    }
}
