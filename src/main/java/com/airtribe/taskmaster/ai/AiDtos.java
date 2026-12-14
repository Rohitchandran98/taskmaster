package com.airtribe.taskmaster.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AiDtos {

    private AiDtos() {
    }

    public record SummaryResponse(Long taskId, String summary, String generator, Instant generatedAt) {
    }

    public record DescriptionDraftRequest(@NotBlank @Size(max = 200) String title, @Size(max = 2000) String notes) {
    }

    public record DescriptionDraftResponse(String description, String generator) {
    }
}
