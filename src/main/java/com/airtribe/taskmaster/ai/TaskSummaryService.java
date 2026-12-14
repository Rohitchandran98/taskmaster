package com.airtribe.taskmaster.ai;

/**
 * Generates task summaries and description drafts. The current implementation is rule-based,
 * but it is an interface so it can be replaced later.
 */
public interface TaskSummaryService {

    String summarize(TaskSummaryInput input);

    String draftDescription(String title, String notes);

    // shown as "generator" in the API response
    String name();
}
