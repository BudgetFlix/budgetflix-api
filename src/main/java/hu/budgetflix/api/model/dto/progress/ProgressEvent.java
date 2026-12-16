package hu.budgetflix.api.model.dto.progress;

import java.util.UUID;

public record ProgressEvent(
        String type,
        UUID jobId,
        Long movieId,
        int completedSegments,
        int percentage,
        boolean streamable
) {
    public static ProgressEvent progress(
            UUID jobId,
            Long movieId,
            int completedSegments,
            int percentage,
            boolean streamable
    ) {
        return new ProgressEvent(
                "progress",
                jobId,
                movieId,
                completedSegments,
                percentage,
                streamable
        );
    }
}
