package com.airtribe.taskmaster.task;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;

// stored as a number so sorting by priority gives URGENT > HIGH > MEDIUM > LOW
public enum TaskPriority {
    LOW(1), MEDIUM(2), HIGH(3), URGENT(4);

    private final int rank;

    TaskPriority(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public static TaskPriority fromRank(int rank) {
        return Arrays.stream(values()).filter(p -> p.rank == rank).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown priority rank " + rank));
    }

    @Converter(autoApply = true)
    public static class RankConverter implements AttributeConverter<TaskPriority, Integer> {
        @Override
        public Integer convertToDatabaseColumn(TaskPriority p) {
            return p == null ? null : p.rank;
        }

        @Override
        public TaskPriority convertToEntityAttribute(Integer rank) {
            return rank == null ? null : fromRank(rank);
        }
    }
}
