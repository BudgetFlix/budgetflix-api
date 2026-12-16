package hu.budgetflix.api.service;

import hu.budgetflix.api.exception.ConflictException;
import hu.budgetflix.api.exception.NotFoundException;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.response.StreamDto;
import hu.budgetflix.api.model.entity.Movie;
import hu.budgetflix.api.repository.MovieRepository;
import org.springframework.stereotype.Service;

@Service
public class StreamService {

    private final MovieRepository movieRepository;


    public StreamService(MovieRepository movieRepository) {
        this.movieRepository = movieRepository;
    }

    public StreamDto getStreamUrl(long id) {
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Movie not found: " + id));

        if (movie.getStatus() == Status.DONE || movie.isStreamable()) {
            return new StreamDto("/stream/movies/" + id + "/hls/index.m3u8");
        }

        throw new ConflictException("Movie is not ready for streaming: " + id);
    }
}
