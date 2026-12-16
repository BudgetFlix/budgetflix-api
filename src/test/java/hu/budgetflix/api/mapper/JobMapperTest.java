package hu.budgetflix.api.mapper;

import hu.budgetflix.api.config.ProgressWebSocketProperties;
import hu.budgetflix.api.model.Status;
import hu.budgetflix.api.model.dto.response.JobDto;
import hu.budgetflix.api.model.entity.Job;
import hu.budgetflix.api.model.entity.Movie;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JobMapperTest {

    @Test
    void buildsJobScopedProgressWebSocketUrl() {
        ProgressWebSocketProperties properties = new ProgressWebSocketProperties();
        properties.setBaseUrl("ws://localhost/ws/progress/");
        JobMapper mapper = new JobMapper(properties);

        UUID jobId = UUID.randomUUID();
        Movie movie = new Movie();
        movie.setId(7L);
        Job job = new Job(jobId, Status.PROCESS, movie, "", new HashMap<>());

        JobDto dto = mapper.toDto(job);

        assertThat(dto.id()).isEqualTo(jobId);
        assertThat(dto.movieId()).isEqualTo(7L);
        assertThat(dto.progressWebSocketUrl())
                .isEqualTo("ws://localhost/ws/progress/" + jobId);
    }
}
