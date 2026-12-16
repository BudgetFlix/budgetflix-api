package hu.budgetflix.api.model.dto.progress;

import java.util.UUID;

public record ProgressErrorEvent(String type, UUID jobId, String message) {

    public static ProgressErrorEvent error(UUID jobId, String message) {
        return new ProgressErrorEvent("error", jobId, message);
    }
}
