package hu.budgetflix.api.service;

import hu.budgetflix.api.config.ProgressProperties;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.progress.ProgressEvent;
import hu.budgetflix.api.model.dto.progress.ProgressState;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import hu.budgetflix.api.websocket.ProgressWebSocketHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ProgressService {

    private final JobRepository jobRepository;
    private final MovieRepository movieRepository;
    private final ProgressStateStore stateStore;
    private final ProgressProperties properties;
    private final ProgressWebSocketHandler webSocketHandler;

    public ProgressService(
            JobRepository jobRepository,
            MovieRepository movieRepository,
            ProgressStateStore stateStore,
            ProgressProperties properties,
            ProgressWebSocketHandler webSocketHandler
    ) {
        this.jobRepository = jobRepository;
        this.movieRepository = movieRepository;
        this.stateStore = stateStore;
        this.properties = properties;
        this.webSocketHandler = webSocketHandler;
    }

    @Transactional
    public void handleProgress(UUID jobId, int completedSegments) {
        if (jobId == null || completedSegments <= 0) {
            return;
        }
        if (stateStore.isCompleted(jobId)) {
            return;
        }

        ProgressState current;
        Long movieId;

        Optional<ProgressState> existing = stateStore.find(jobId);
        if (existing.isPresent()) {
            current = existing.get();
            movieId = current.movieId();
        } else {
            Job job = jobRepository.findById(jobId).orElse(null);
            if (job == null || job.getStatus() != Status.PROCESS || job.getMovie() == null) {
                return;
            }
            movieId = job.getMovie().getId();
            current = new ProgressState(jobId.toString(), movieId, 0, 0, false, 0L);
        }

        if (completedSegments <= current.completedSegments()) {
            return;
        }

        int percentage = calculatePercentage(completedSegments);
        boolean streamable = current.streamable() || completedSegments >= properties.getStreamableSegments();
        boolean becameStreamable = !current.streamable() && streamable;

        if (becameStreamable) {
            movieRepository.markStreamable(movieId);
        }

        ProgressState updated = new ProgressState(
                jobId.toString(),
                movieId,
                completedSegments,
                percentage,
                streamable,
                System.currentTimeMillis()
        );

        if (!stateStore.saveIfNotCompleted(jobId, updated, properties.getRedisTtl())) {
            return;
        }

        webSocketHandler.broadcast(ProgressEvent.progress(
                jobId,
                movieId,
                completedSegments,
                percentage,
                streamable
        ));
    }

    public int calculatePercentage(int completedSegments) {
        long percentage = Math.round(
                completedSegments * 100.0 / properties.getStreamableSegments()
        );
        return (int) Math.min(100, percentage);
    }

    public void completeJob(UUID jobId) {
        if (jobId == null) {
            return;
        }
        stateStore.markCompleted(jobId, properties.getRedisTtl());
    }

    public void resetJob(UUID jobId) {
        if (jobId == null) {
            return;
        }
        stateStore.reset(jobId);
    }
}
