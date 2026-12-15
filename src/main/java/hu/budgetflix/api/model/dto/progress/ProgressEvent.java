package hu.budgetflix.api.model.dto.progress;

import java.util.UUID;

public record ProgressEvent(
        UUID jobId,
        Long movieId,
        int completedSegments,
        int percentage,
        boolean streamable
) {
}
