package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.BadRequestException;
import hu.budgetflix.api.exception.ConflictException;
import hu.budgetflix.api.exception.ExternalServiceException;
import hu.budgetflix.api.model.MediaType;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.message.MediaRetryMsg;
import hu.budgetflix.api.model.dto.request.UploadMedia;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.producer.VideoProducer;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;

import java.util.HashMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UploadServiceTest {

    @Mock
    private VideoProducer producer;

    @Mock
    private MovieRepository movieRepository;

    @Mock
    private JobRepository jobRepository;

    @Mock
    private ProgressService progressService;

    private UploadService service;

    @BeforeEach
    void setUp() {
        service = new UploadService(
                producer,
                movieRepository,
                jobRepository,
                progressService
        );
    }

    @Test
    void uploadMovieStoresDurationFromRequest() {
        UUID jobId = UUID.randomUUID();
        when(movieRepository.save(any(Movie.class))).thenAnswer(invocation -> {
            Movie movie = invocation.getArgument(0);
            movie.setId(11L);
            return movie;
        });

        service.uploadMovie(new UploadMedia(
                jobId,
                "Test Movie",
                MediaType.MOVIE,
                videos(),
                "Test overview",
                123.45
        ));

        ArgumentCaptor<Movie> movieCaptor = ArgumentCaptor.forClass(Movie.class);
        verify(movieRepository).save(movieCaptor.capture());
        assertThat(movieCaptor.getValue().getDuration()).isEqualTo(123.45);
    }

    @Test
    void uploadMovieDefaultsMissingOverviewToEmptyString() {
        UUID jobId = UUID.randomUUID();
        when(movieRepository.save(any(Movie.class))).thenAnswer(invocation -> {
            Movie movie = invocation.getArgument(0);
            movie.setId(11L);
            return movie;
        });

        service.uploadMovie(new UploadMedia(jobId, "First Movie", MediaType.MOVIE,
                videos(), null, 10.0));
        service.uploadMovie(new UploadMedia(UUID.randomUUID(), "Second Movie", MediaType.MOVIE,
                videos(), "   ", 10.0));

        ArgumentCaptor<Movie> movieCaptor = ArgumentCaptor.forClass(Movie.class);
        verify(movieRepository, times(2)).save(movieCaptor.capture());
        assertThat(movieCaptor.getAllValues())
                .extracting(Movie::getOverview)
                .containsOnly("");
    }

    @Test
    void uploadMovieRejectsNullRequest() {
        assertThatThrownBy(() -> service.uploadMovie(null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must not be null");
    }

    @Test
    void uploadMovieRejectsMissingFields() {
        UUID jobId = UUID.randomUUID();

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(null, "Title", MediaType.MOVIE,
                videos(), "overview", 10.0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("jobID");

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, " ", MediaType.MOVIE,
                videos(), "overview", 10.0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("title");

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, "Title", null,
                videos(), "overview", 10.0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("type");

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, "Title", MediaType.MOVIE,
                new HashMap<>(), "overview", 10.0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("videos");

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, "Title", MediaType.MOVIE,
                videos(), "overview", 0.0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("duration");
    }

    @Test
    void uploadMovieRejectsDuplicateJob() {
        UUID jobId = UUID.randomUUID();
        when(jobRepository.existsById(jobId)).thenReturn(true);

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, "Title", MediaType.MOVIE,
                videos(), "overview", 10.0)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining(jobId.toString());

        verify(movieRepository, never()).save(any(Movie.class));
        verify(jobRepository, never()).save(any(Job.class));
    }

    @Test
    void uploadMovieWrapsBrokerFailure() {
        UUID jobId = UUID.randomUUID();
        when(movieRepository.save(any(Movie.class))).thenAnswer(invocation -> {
            Movie movie = invocation.getArgument(0);
            movie.setId(11L);
            return movie;
        });
        doThrow(new AmqpException("broker down")).when(producer).send(any());

        assertThatThrownBy(() -> service.uploadMovie(new UploadMedia(jobId, "Title", MediaType.MOVIE,
                videos(), "overview", 10.0)))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("Failed to queue");
    }

    @Test
    void doneMarksMovieStreamableAndClearsProgress() {
        UUID jobId = UUID.randomUUID();
        Movie movie = movie(5L);
        Job job = job(jobId, movie);
        when(jobRepository.getJobById(jobId)).thenReturn(job);

        service.handleRetryMovieMsg(new MediaRetryMsg(jobId, Status.DONE, null));

        assertThat(movie.getStatus()).isEqualTo(Status.DONE);
        assertThat(movie.isStreamable()).isTrue();
        verify(movieRepository).save(movie);
        verify(jobRepository).delete(job);
        verify(progressService).completeJob(jobId);
    }

    @Test
    void errorMarksJobAndMovieErrorAndClearsProgress() {
        UUID jobId = UUID.randomUUID();
        Movie movie = movie(8L);
        Job job = job(jobId, movie);
        when(jobRepository.getJobById(jobId)).thenReturn(job);

        service.handleRetryMovieMsg(new MediaRetryMsg(jobId, Status.ERROR, "ffmpeg failed"));

        assertThat(movie.getStatus()).isEqualTo(Status.ERROR);
        assertThat(job.getStatus()).isEqualTo(Status.ERROR);
        assertThat(job.getErrorMsg()).isEqualTo("ffmpeg failed");
        verify(movieRepository).save(movie);
        verify(jobRepository).save(job);
        verify(progressService).completeJob(jobId);
    }

    @Test
    void finalStatusForMissingJobStillClearsProgress() {
        UUID jobId = UUID.randomUUID();
        when(jobRepository.getJobById(jobId)).thenReturn(null);

        service.handleRetryMovieMsg(new MediaRetryMsg(jobId, Status.DONE, null));

        verify(progressService).completeJob(jobId);
    }

    private HashMap<Integer, String> videos() {
        HashMap<Integer, String> videos = new HashMap<>();
        videos.put(1080, "/uploads/test-1080.mp4");
        return videos;
    }

    private Movie movie(Long id) {
        Movie movie = new Movie();
        movie.setId(id);
        movie.setStatus(Status.PROCESS);
        return movie;
    }

    private Job job(UUID jobId, Movie movie) {
        return new Job(jobId, Status.PROCESS, movie, "", new HashMap<>());
    }
}
