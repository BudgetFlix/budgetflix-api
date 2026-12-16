package hu.budgetflix.api.client;


import hu.budgetflix.api.exception.ExternalServiceException;
import hu.budgetflix.api.model.dto.request.TmdbSearchRawDto;
import hu.budgetflix.api.model.dto.response.TmdbSearchResponse;
import hu.budgetflix.api.logging.OutboundHttpLoggingInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;


@Component
public class TmdbClient {

    private final RestClient restClient;

    public TmdbClient(
            @Value("${TMDB_ACCESS_TOKEN}") String accessToken,
            OutboundHttpLoggingInterceptor outboundHttpLoggingInterceptor
    ) {
        this.restClient = RestClient.builder()
                .baseUrl("https://api.themoviedb.org/3")
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .requestInterceptor(outboundHttpLoggingInterceptor)
                .build();
    }

    public List<TmdbSearchRawDto> search(String query) {
        try {
            TmdbSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search/multi")
                            .queryParam("query", query)
                            .queryParam("include_adult", false)
                            .queryParam("page", 1)
                            .build())
                    .retrieve()
                    .body(TmdbSearchResponse.class);

            if (response == null || response.results() == null) {
                throw new ExternalServiceException("TMDB returned an empty response");
            }

            return response.results();
        } catch (RestClientResponseException e) {
            throw new ExternalServiceException(
                    "TMDB request failed with status " + e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "TMDB service is unavailable", e);
        }
    }
}
