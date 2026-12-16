package hu.budgetflix.api.controller;

import hu.budgetflix.api.exception.ConflictException;
import hu.budgetflix.api.exception.ExternalServiceException;
import hu.budgetflix.api.exception.NotFoundException;
import hu.budgetflix.api.service.JobService;
import hu.budgetflix.api.service.MetaDataService;
import hu.budgetflix.api.service.StreamService;
import hu.budgetflix.api.service.UploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ControllerErrorHandlingTest {

    @Mock
    private StreamService streamService;

    @Mock
    private JobService jobService;

    @Mock
    private MetaDataService metaDataService;

    @Mock
    private UploadService uploadService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new StreamController(streamService),
                        new JobController(jobService),
                        new MetaDataController(metaDataService),
                        new UploadController(uploadService)
                )
                .setControllerAdvice(new AdviceController())
                .build();
    }

    @Test
    void streamNotFoundReturnsJsonError() throws Exception {
        when(streamService.getStreamUrl(1L)).thenThrow(new NotFoundException("Movie not found: 1"));

        mockMvc.perform(get("/api/stream/1"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Movie not found: 1"))
                .andExpect(jsonPath("$.path").value("/api/stream/1"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void streamNotReadyReturnsConflict() throws Exception {
        when(streamService.getStreamUrl(1L)).thenThrow(new ConflictException("Movie is not ready for streaming: 1"));

        mockMvc.perform(get("/api/stream/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Movie is not ready for streaming: 1"));
    }

    @Test
    void invalidUuidPathReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/job/not-a-uuid/retry"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter: id"));
    }

    @Test
    void missingQueryParameterReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/metadata/client"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Missing required parameter: query"));
    }

    @Test
    void malformedJsonBodyReturnsBadRequest() throws Exception {
        mockMvc.perform(put("/api/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void retryMissingJobReturnsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new NotFoundException("Job not found: " + id)).when(jobService).retry(id);

        mockMvc.perform(post("/api/job/" + id + "/retry"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Job not found: " + id));
    }

    @Test
    void externalServiceErrorReturnsBadGateway() throws Exception {
        when(metaDataService.searchMulti("test"))
                .thenThrow(new ExternalServiceException("TMDB request failed with status 401"));

        mockMvc.perform(get("/api/metadata/client").param("query", "test"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.error").value("Bad Gateway"))
                .andExpect(jsonPath("$.message").value("TMDB request failed with status 401"));
    }

    @Test
    void unexpectedErrorReturnsGenericInternalServerError() throws Exception {
        when(streamService.getStreamUrl(2L)).thenThrow(new IllegalStateException("secret internal detail"));

        mockMvc.perform(get("/api/stream/2"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }
}
