package io.github.jvpgjava.teamgrando.habit.domain.model;

import java.time.LocalDate;
import java.time.temporal.WeekFields;

public enum HabitFrequency {
    DAILY,
    WEEKLY;

    public String periodKey(LocalDate localDate) {
        if (this == DAILY) {
            return localDate.toString();
        }
        int weekYear = localDate.get(WeekFields.ISO.weekBasedYear());
        int week = localDate.get(WeekFields.ISO.weekOfWeekBasedYear());
        return String.format("%04d-W%02d", weekYear, week);
    }
}
