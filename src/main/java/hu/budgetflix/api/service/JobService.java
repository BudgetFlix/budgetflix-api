package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.ExternalServiceException;
import hu.budgetflix.api.exception.NotFoundException;
import hu.budgetflix.api.mapper.JobMapper;
import hu.budgetflix.api.model.dto.message.MediaMessage;
import hu.budgetflix.api.model.dto.response.JobDto;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.producer.VideoProducer;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import org.springframework.amqp.AmqpException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final MovieRepository movieRepository;
    private final JobMapper jobMapper;
    private final VideoProducer videoProducer;
    private final ProgressService progressService;

    public JobService(
            JobRepository jobRepository,
            MovieRepository movieRepository,
            JobMapper jobMapper,
            VideoProducer videoProducer,
            ProgressService progressService
    ) {
        this.jobRepository = jobRepository;
        this.movieRepository = movieRepository;
        this.jobMapper = jobMapper;
        this.videoProducer = videoProducer;
        this.progressService = progressService;
    }

    public List<JobDto> getAllJob() {
        return jobRepository.getJobsBy()
                .stream()
                .map(jobMapper::toDto)
                .toList();
    }

    @Transactional
    public void retry(UUID id) {
        Job job = jobRepository.getJobById(id);
        if (job == null) {
            throw new NotFoundException("Job not found: " + id);
        }

        Movie movie = job.getMovie();
        if (movie == null) {
            throw new NotFoundException("Movie not found for job: " + id);
        }

        job.setStatus(Status.PROCESS);
        job.setErrorMsg("");
        jobRepository.save(job);

        movie.setStatus(Status.PROCESS);
        movie.setStreamable(false);
        movieRepository.save(movie);

        progressService.resetJob(id);

        MediaMessage msg = new MediaMessage(job.getId(), movie.getId(), job.getVideos(),movie.getMediaType(),true);
        try {
            videoProducer.send(msg);
        } catch (AmqpException e) {
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "Failed to queue retry job", e);
        }
    }
}
