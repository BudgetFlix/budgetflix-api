package hu.budgetflix.api.mapper;

import hu.budgetflix.api.config.ProgressWebSocketProperties;
import hu.budgetflix.api.model.dto.response.JobDto;
import hu.budgetflix.api.model.entity.Job;
import org.springframework.stereotype.Component;

@Component
public class JobMapper {

    private final ProgressWebSocketProperties progressWebSocketProperties;

    public JobMapper(ProgressWebSocketProperties progressWebSocketProperties) {
        this.progressWebSocketProperties = progressWebSocketProperties;
    }

    public JobDto toDto (Job job) {
        Long movieId = job.getMovie() != null ? job.getMovie().getId() : null;
        String baseUrl = progressWebSocketProperties.getBaseUrl();
        String progressWebSocketUrl = baseUrl != null
                ? trimTrailingSlash(baseUrl) + "/" + job.getId()
                : null;
        return new JobDto(
                job.getId(),
                movieId,
                job.getStatus(),
                job.getErrorMsg(),
                progressWebSocketUrl
        );
    }

    private String trimTrailingSlash(String url) {
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
