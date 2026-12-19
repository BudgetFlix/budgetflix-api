package hu.budgetflix.api.service;

import hu.budgetflix.api.config.ProgressProperties;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.progress.ProgressEvent;
import hu.budgetflix.api.model.dto.progress.ProgressState;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.repository.JobRepository;
import hu.budgetflix.api.repository.MovieRepository;
import hu.budgetflix.api.websocket.ProgressWebSocketHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private MovieRepository movieRepository;

    @Mock
    private ProgressStateStore stateStore;

    @Mock
    private ProgressWebSocketHandler webSocketHandler;

    private ProgressProperties properties;
    private ProgressService service;

    @BeforeEach
    void setUp() {
        properties = new ProgressProperties();
        properties.setStreamableSegments(20);
        properties.setRedisTtl(Duration.ofMinutes(20));
        service = new ProgressService(
                jobRepository,
                movieRepository,
                stateStore,
                properties,
                webSocketHandler
        );
    }

    @Test
    void firstMessageCreatesStateAndBroadcastsProgress() {
        UUID jobId = UUID.randomUUID();
        Movie movie = movie(7L);
        Job job = new Job(jobId, Status.PROCESS, movie, "", new HashMap<>());

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.empty());
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(stateStore.saveIfNotCompleted(eq(jobId), any(), any())).thenReturn(true);

        service.handleProgress(jobId, 1);

        ArgumentCaptor<ProgressState> stateCaptor = ArgumentCaptor.forClass(ProgressState.class);
        verify(stateStore).saveIfNotCompleted(eq(jobId), stateCaptor.capture(), eq(Duration.ofMinutes(20)));
        ProgressState state = stateCaptor.getValue();
        assertThat(state.movieId()).isEqualTo(7L);
        assertThat(state.completedSegments()).isEqualTo(1);
        assertThat(state.percentage()).isEqualTo(5);
        assertThat(state.streamable()).isFalse();

        ArgumentCaptor<ProgressEvent> eventCaptor = ArgumentCaptor.forClass(ProgressEvent.class);
        verify(webSocketHandler).broadcast(eventCaptor.capture());
        ProgressEvent event = eventCaptor.getValue();
        assertThat(event.jobId()).isEqualTo(jobId);
        assertThat(event.movieId()).isEqualTo(7L);
        assertThat(event.completedSegments()).isEqualTo(1);
        assertThat(event.percentage()).isEqualTo(5);
        assertThat(event.streamable()).isFalse();
        verify(movieRepository, never()).markStreamable(any());
    }

    @Test
    void rejectsJobThatIsNotProcessing() {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, Status.ERROR, movie(7L), "", new HashMap<>());

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.empty());
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));

        service.handleProgress(jobId, 1);

        verify(stateStore, never()).saveIfNotCompleted(any(), any(), any());
        verifyNoInteractions(webSocketHandler);
        verifyNoInteractions(movieRepository);
    }

    @Test
    void rejectsMissingJob() {
        UUID jobId = UUID.randomUUID();

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.empty());
        when(jobRepository.findById(jobId)).thenReturn(Optional.empty());

        service.handleProgress(jobId, 1);

        verify(stateStore, never()).saveIfNotCompleted(any(), any(), any());
        verifyNoInteractions(webSocketHandler);
    }

    @Test
    void ignoresDuplicateAndStaleCounts() {
        UUID jobId = UUID.randomUUID();
        ProgressState existing = new ProgressState(jobId.toString(), 7L, 3, 15, false, 0L);

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.of(existing));

        service.handleProgress(jobId, 3);
        service.handleProgress(jobId, 2);

        verify(stateStore, never()).saveIfNotCompleted(any(), any(), any());
        verifyNoInteractions(webSocketHandler);
    }

    @Test
    void marksStreamableOnlyOnceAtTwentySegments() {
        UUID jobId = UUID.randomUUID();
        ProgressState atNineteen = new ProgressState(jobId.toString(), 7L, 19, 95, false, 0L);
        ProgressState atTwenty = new ProgressState(jobId.toString(), 7L, 20, 100, true, 0L);

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.of(atNineteen), Optional.of(atTwenty));
        when(stateStore.saveIfNotCompleted(eq(jobId), any(), any())).thenReturn(true);

        service.handleProgress(jobId, 20);
        service.handleProgress(jobId, 21);

        verify(movieRepository, times(1)).markStreamable(7L);
        ArgumentCaptor<ProgressState> stateCaptor = ArgumentCaptor.forClass(ProgressState.class);
        verify(stateStore, times(2)).saveIfNotCompleted(eq(jobId), stateCaptor.capture(), any());
        assertThat(stateCaptor.getAllValues().get(0).streamable()).isTrue();
        assertThat(stateCaptor.getAllValues().get(0).percentage()).isEqualTo(100);
        assertThat(stateCaptor.getAllValues().get(1).streamable()).isTrue();
        assertThat(stateCaptor.getAllValues().get(1).percentage()).isEqualTo(100);

        ArgumentCaptor<ProgressEvent> eventCaptor = ArgumentCaptor.forClass(ProgressEvent.class);
        verify(webSocketHandler, times(2)).broadcast(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues()).allMatch(ProgressEvent::streamable);
    }

    @Test
    void calculatesDurationBasedPercentage() {
        assertThat(service.calculatePercentage(1, 120.0)).isEqualTo(5);
        assertThat(service.calculatePercentage(10, 120.0)).isEqualTo(50);
        assertThat(service.calculatePercentage(20, 120.0)).isEqualTo(100);
        assertThat(service.calculatePercentage(1, 60.0)).isEqualTo(10);
        assertThat(service.calculatePercentage(5, 60.0)).isEqualTo(50);
        assertThat(service.calculatePercentage(50, 60.0)).isEqualTo(100);
    }

    @Test
    void fallsBackToSegmentThresholdWhenDurationIsMissingOrInvalid() {
        assertThat(service.calculatePercentage(1, null)).isEqualTo(5);
        assertThat(service.calculatePercentage(10, 0.0)).isEqualTo(50);
        assertThat(service.calculatePercentage(19, -1.0)).isEqualTo(95);
        assertThat(service.calculatePercentage(20, 0.0)).isEqualTo(100);
    }

    @Test
    void usesAndStoresMovieDurationForPercentage() {
        UUID jobId = UUID.randomUUID();
        Movie movie = movie(7L);
        movie.setDuration(60.0);
        Job job = new Job(jobId, Status.PROCESS, movie, "", new HashMap<>());

        when(stateStore.isCompleted(jobId)).thenReturn(false);
        when(stateStore.find(jobId)).thenReturn(Optional.empty());
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(stateStore.saveIfNotCompleted(eq(jobId), any(), any())).thenReturn(true);

        service.handleProgress(jobId, 3);

        ArgumentCaptor<ProgressState> stateCaptor = ArgumentCaptor.forClass(ProgressState.class);
        verify(stateStore).saveIfNotCompleted(eq(jobId), stateCaptor.capture(), eq(Duration.ofMinutes(20)));
        assertThat(stateCaptor.getValue().percentage()).isEqualTo(30);
        assertThat(stateCaptor.getValue().durationSeconds()).isEqualTo(60.0);

        ArgumentCaptor<ProgressEvent> eventCaptor = ArgumentCaptor.forClass(ProgressEvent.class);
        verify(webSocketHandler).broadcast(eventCaptor.capture());
        assertThat(eventCaptor.getValue().percentage()).isEqualTo(30);
    }

    @Test
    void ignoresLateProgressAfterCompletion() {
        UUID jobId = UUID.randomUUID();

        when(stateStore.isCompleted(jobId)).thenReturn(true);

        service.handleProgress(jobId, 5);

        verify(stateStore, never()).find(any());
        verifyNoInteractions(jobRepository);
        verifyNoInteractions(movieRepository);
        verifyNoInteractions(webSocketHandler);
    }

    @Test
    void supportsMultipleConcurrentJobsIndependently() {
        UUID jobA = UUID.randomUUID();
        UUID jobB = UUID.randomUUID();
        when(stateStore.isCompleted(any())).thenReturn(false);
        when(stateStore.find(jobA)).thenReturn(Optional.empty());
        when(stateStore.find(jobB)).thenReturn(Optional.empty());
        when(jobRepository.findById(jobA)).thenReturn(Optional.of(
                new Job(jobA, Status.PROCESS, movie(1L), "", new HashMap<>())));
        when(jobRepository.findById(jobB)).thenReturn(Optional.of(
                new Job(jobB, Status.PROCESS, movie(2L), "", new HashMap<>())));
        when(stateStore.saveIfNotCompleted(any(), any(), any())).thenReturn(true);

        service.handleProgress(jobA, 1);
        service.handleProgress(jobB, 20);

        ArgumentCaptor<ProgressEvent> eventCaptor = ArgumentCaptor.forClass(ProgressEvent.class);
        verify(webSocketHandler, times(2)).broadcast(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues())
                .extracting(ProgressEvent::jobId)
                .containsExactly(jobA, jobB);
        assertThat(eventCaptor.getAllValues().get(0).streamable()).isFalse();
        assertThat(eventCaptor.getAllValues().get(1).streamable()).isTrue();
    }

    @Test
    void completesAndResetsState() {
        UUID jobId = UUID.randomUUID();

        service.completeJob(jobId);
        service.resetJob(jobId);

        verify(stateStore).markCompleted(jobId, Duration.ofMinutes(20));
        verify(stateStore).reset(jobId);
    }

    private Movie movie(Long id) {
        Movie movie = new Movie();
        movie.setId(id);
        return movie;
    }
}
