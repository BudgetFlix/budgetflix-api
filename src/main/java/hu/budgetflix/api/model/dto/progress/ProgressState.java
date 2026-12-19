package hu.budgetflix.api.model.dto.progress;

public record ProgressState(
        String jobId,
        Long movieId,
        int completedSegments,
        int percentage,
        boolean streamable,
        Double durationSeconds,
        long updatedAt
) {
    public ProgressState(
            String jobId,
            Long movieId,
            int completedSegments,
            int percentage,
            boolean streamable,
            long updatedAt
    ) {
        this(jobId, movieId, completedSegments, percentage, streamable, null, updatedAt);
    }
}
