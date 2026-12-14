package com.airtribe.taskmaster.ai;

import com.airtribe.taskmaster.ai.AiDtos.DescriptionDraftRequest;
import com.airtribe.taskmaster.ai.AiDtos.DescriptionDraftResponse;
import com.airtribe.taskmaster.ai.AiDtos.SummaryResponse;
import com.airtribe.taskmaster.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "AI assistant", description = "Task summaries and description drafts (rule-based)")
public class AiController {

    private final TaskInsightsService insights;

    public AiController(TaskInsightsService insights) {
        this.insights = insights;
    }

    @GetMapping("/api/v1/tasks/{taskId}/summary")
    @Operation(summary = "Summarise a task and its discussion")
    public SummaryResponse summary(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId) {
        return insights.summarize(taskId, me.id());
    }

    @PostMapping("/api/v1/ai/description-draft")
    @Operation(summary = "Draft a task description from a title and notes")
    public DescriptionDraftResponse draft(@Valid @RequestBody DescriptionDraftRequest request) {
        return insights.draftDescription(request.title(), request.notes());
    }
}
