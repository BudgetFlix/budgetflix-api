package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.ConflictException;
import hu.budgetflix.api.exception.NotFoundException;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.response.StreamDto;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StreamServiceTest {

    @Mock
    private MovieRepository movieRepository;

    private StreamService service;

    @BeforeEach
    void setUp() {
        service = new StreamService(movieRepository);
    }

    @Test
    void allowsStreamingWhileProcessingWhenStreamable() {
        Movie movie = movie(Status.PROCESS);
        movie.setStreamable(true);
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie));

        StreamDto dto = service.getStreamUrl(1L);

        assertThat(dto.path()).isEqualTo("/stream/movies/1/hls/index.m3u8");
    }

    @Test
    void rejectsStreamingWhileProcessingWhenNotStreamable() {
        Movie movie = movie(Status.PROCESS);
        movie.setStreamable(false);
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie));

        assertThatThrownBy(() -> service.getStreamUrl(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not ready");
    }

    @Test
    void missingMovieThrowsNotFound() {
        when(movieRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStreamUrl(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void allowsStreamingWhenDoneEvenIfFlagNotSet() {
        Movie movie = movie(Status.DONE);
        movie.setStreamable(false);
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie));

        assertThat(service.getStreamUrl(1L).path()).isEqualTo("/stream/movies/1/hls/index.m3u8");
    }

    private Movie movie(Status status) {
        Movie movie = new Movie();
        movie.setId(1L);
        movie.setStatus(status);
        return movie;
    }
}
