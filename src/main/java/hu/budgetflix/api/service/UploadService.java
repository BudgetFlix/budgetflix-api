package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.BadRequestException;
import hu.budgetflix.api.exception.ConflictException;
import hu.budgetflix.api.exception.ExternalServiceException;
import hu.budgetflix.api.model.MediaType;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.message.MediaMessage;
import hu.budgetflix.api.model.dto.message.MediaRetryMsg;
import hu.budgetflix.api.model.dto.request.UploadMedia;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.producer.VideoProducer;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import jakarta.transaction.Transactional;
import org.springframework.amqp.AmqpException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class UploadService {

    private final VideoProducer producer;
    private final MovieRepository movieRepository;
    private final JobRepository jobRepository;
    private final ProgressService progressService;

    public UploadService(
            VideoProducer producer,
            MovieRepository movieRepository,
            JobRepository jobRepository,
            ProgressService progressService
    ) {
        this.producer = producer;
        this.movieRepository = movieRepository;
        this.jobRepository = jobRepository;
        this.progressService = progressService;
    }

    public void uploadMovie(UploadMedia metaData) {
        validateUpload(metaData);

        if (jobRepository.existsById(metaData.jobID())) {
            throw new ConflictException("Job already exists: " + metaData.jobID());
        }

        Movie movie = new Movie();
        movie.setTitle(metaData.title());
        movie.setOverview(defaultOverview(metaData.overview()));
        movie.setDuration(metaData.duration());
        movie.setStatus(Status.PROCESS);
        movie.setMediaType(MediaType.MOVIE);

        Movie savedMovie = movieRepository.save(movie);

        Job job = new Job(metaData.jobID(),Status.PROCESS,savedMovie,"",metaData.videos());
        jobRepository.save(job);

        MediaMessage message = new MediaMessage(
                metaData.jobID(),
                savedMovie.getId(),
                metaData.videos(),
                metaData.type(),
                false
        );

        try {
            producer.send(message);
        } catch (AmqpException e) {
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "Failed to queue upload job", e);
        }
    }

    private String defaultOverview(String overview) {
        if (overview == null || overview.isBlank()) {
            return "";
        }
        return overview;
    }

    private void validateUpload(UploadMedia metaData) {
        if (metaData == null) {
            throw new BadRequestException("Upload request must not be null");
        }
        if (metaData.jobID() == null) {
            throw new BadRequestException("jobID is required");
        }
        if (metaData.title() == null || metaData.title().isBlank()) {
            throw new BadRequestException("title is required");
        }
        if (metaData.type() == null) {
            throw new BadRequestException("type is required");
        }
        if (metaData.videos() == null || metaData.videos().isEmpty()) {
            throw new BadRequestException("videos is required");
        }
        for (Map.Entry<Integer, String> entry : metaData.videos().entrySet()) {
            if (entry.getKey() == null || entry.getKey() <= 0
                    || entry.getValue() == null || entry.getValue().isBlank()) {
                throw new BadRequestException("videos must contain valid quality to path mappings");
            }
        }
        if (metaData.duration() == null || metaData.duration() <= 0) {
            throw new BadRequestException("duration must be positive");
        }
    }

    @Transactional
    public void handleRetryMovieMsg (MediaRetryMsg msg) {
        Job job = jobRepository.getJobById(msg.id());
        if (job == null) {
            progressService.completeJob(msg.id());
            return;
        }
        Movie movie =  job.getMovie();

        if(Status.isDone(msg.status())){
            movie.setStatus(Status.DONE);
            movie.setStreamable(true);
            movieRepository.save(movie);
            jobRepository.delete(job);
        } else {
            movie.setStatus(Status.ERROR);
            job.setStatus(Status.ERROR);
            job.setErrorMsg(msg.errorMsg());

            movieRepository.save(movie);
            jobRepository.save(job);
        }

        progressService.completeJob(msg.id());
    }
}
