package hu.budgetflix.api.service;

import hu.budgetflix.api.client.TmdbClient;
import hu.budgetflix.api.exception.BadRequestException;
import hu.budgetflix.api.exception.ExternalServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetaDataServiceTest {

    @Mock
    private TmdbClient tmdbClient;

    private MetaDataService service;

    @BeforeEach
    void setUp() {
        service = new MetaDataService(tmdbClient);
    }

    @Test
    void blankQueryIsRejected() {
        assertThatThrownBy(() -> service.searchMulti("   "))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("query");

        verifyNoInteractions(tmdbClient);
    }

    @Test
    void tmdbFailurePropagatesAsExternalServiceError() {
        when(tmdbClient.search(anyString()))
                .thenThrow(new ExternalServiceException("TMDB service is unavailable"));

        assertThatThrownBy(() -> service.searchMulti("test"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("unavailable");
    }
}
