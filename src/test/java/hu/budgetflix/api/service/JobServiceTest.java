package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.NotFoundException;
import hu.budgetflix.api.mapper.JobMapper;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.message.MediaMessage;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.producer.VideoProducer;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private MovieRepository movieRepository;

    @Mock
    private JobMapper jobMapper;

    @Mock
    private VideoProducer videoProducer;

    @Mock
    private ProgressService progressService;

    private JobService service;

    @BeforeEach
    void setUp() {
        service = new JobService(
                jobRepository,
                movieRepository,
                jobMapper,
                videoProducer,
                progressService
        );
    }

    @Test
    void retryResetsJobAndMovieStateAndClearsProgress() {
        UUID jobId = UUID.randomUUID();
        Movie movie = new Movie();
        movie.setId(11L);
        movie.setStatus(Status.ERROR);
        movie.setStreamable(true);
        Job job = new Job(jobId, Status.ERROR, movie, "old error", new HashMap<>());
        when(jobRepository.getJobById(jobId)).thenReturn(job);

        service.retry(jobId);

        assertThat(job.getStatus()).isEqualTo(Status.PROCESS);
        assertThat(job.getErrorMsg()).isEmpty();
        assertThat(movie.getStatus()).isEqualTo(Status.PROCESS);
        assertThat(movie.isStreamable()).isFalse();
        verify(jobRepository).save(job);
        verify(movieRepository).save(movie);
        verify(progressService).resetJob(jobId);
        verify(videoProducer).send(any(MediaMessage.class));
    }

    @Test
    void retryMissingJobThrowsNotFound() {
        UUID jobId = UUID.randomUUID();
        when(jobRepository.getJobById(jobId)).thenReturn(null);

        assertThatThrownBy(() -> service.retry(jobId))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining(jobId.toString());
    }
}
