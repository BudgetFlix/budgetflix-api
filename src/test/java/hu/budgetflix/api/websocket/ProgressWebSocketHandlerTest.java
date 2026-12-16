package hu.budgetflix.api.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.progress.ProgressEvent;
import hu.budgetflix.api.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressWebSocketHandlerTest {

    @Mock
    private WebSocketSession sessionOne;

    @Mock
    private WebSocketSession sessionTwo;

    @Mock
    private JobRepository jobRepository;

    private ObjectMapper objectMapper;
    private ProgressWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        handler = new ProgressWebSocketHandler(objectMapper, jobRepository);
    }

    @Test
    void broadcastsOnlyToSubscribersOfTheRequestedJob() throws Exception {
        UUID jobOne = UUID.randomUUID();
        UUID jobTwo = UUID.randomUUID();
        when(sessionOne.getAttributes()).thenReturn(Map.of(
                ProgressWebSocketHandshakeInterceptor.JOB_ID_ATTRIBUTE, jobOne));
        when(sessionTwo.getAttributes()).thenReturn(Map.of(
                ProgressWebSocketHandshakeInterceptor.JOB_ID_ATTRIBUTE, jobTwo));
        when(jobRepository.existsById(jobOne)).thenReturn(true);
        when(jobRepository.existsById(jobTwo)).thenReturn(true);
        when(sessionOne.isOpen()).thenReturn(true);
        when(sessionTwo.isOpen()).thenReturn(true);

        handler.afterConnectionEstablished(sessionOne);
        handler.afterConnectionEstablished(sessionTwo);

        handler.broadcast(ProgressEvent.progress(jobOne, 1L, 12, 60, false));
        handler.broadcast(ProgressEvent.progress(jobTwo, 2L, 20, 100, true));

        ArgumentCaptor<TextMessage> oneCaptor = ArgumentCaptor.forClass(TextMessage.class);
        ArgumentCaptor<TextMessage> twoCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(sessionOne, times(1)).sendMessage(oneCaptor.capture());
        verify(sessionTwo, times(1)).sendMessage(twoCaptor.capture());

        JsonNode first = objectMapper.readTree(oneCaptor.getValue().getPayload());
        assertThat(first.get("type").asText()).isEqualTo("progress");
        assertThat(first.get("jobId").asText()).isEqualTo(jobOne.toString());
        assertThat(first.get("movieId").asLong()).isEqualTo(1L);
        assertThat(first.get("completedSegments").asInt()).isEqualTo(12);
        assertThat(first.get("percentage").asInt()).isEqualTo(60);
        assertThat(first.get("streamable").asBoolean()).isFalse();

        JsonNode second = objectMapper.readTree(twoCaptor.getValue().getPayload());
        assertThat(second.get("jobId").asText()).isEqualTo(jobTwo.toString());
        assertThat(second.get("completedSegments").asInt()).isEqualTo(20);
        assertThat(second.get("percentage").asInt()).isEqualTo(100);
        assertThat(second.get("streamable").asBoolean()).isTrue();

        handler.afterConnectionClosed(sessionOne, CloseStatus.NORMAL);
        handler.broadcast(ProgressEvent.progress(jobOne, 1L, 13, 65, false));

        verify(sessionOne, times(1)).sendMessage(any(TextMessage.class));
        verify(sessionTwo, times(1)).sendMessage(any(TextMessage.class));
    }

    @Test
    void sendsErrorAndClosesWhenJobDoesNotExist() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(sessionOne.getAttributes()).thenReturn(Map.of(
                ProgressWebSocketHandshakeInterceptor.JOB_ID_ATTRIBUTE, jobId));
        when(jobRepository.existsById(jobId)).thenReturn(false);

        handler.afterConnectionEstablished(sessionOne);

        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        ArgumentCaptor<CloseStatus> closeCaptor = ArgumentCaptor.forClass(CloseStatus.class);
        verify(sessionOne).sendMessage(messageCaptor.capture());
        verify(sessionOne).close(closeCaptor.capture());

        JsonNode error = objectMapper.readTree(messageCaptor.getValue().getPayload());
        assertThat(error.get("type").asText()).isEqualTo("error");
        assertThat(error.get("jobId").asText()).isEqualTo(jobId.toString());
        assertThat(error.get("message").asText()).isEqualTo("Job not found");
        assertThat(closeCaptor.getValue().getCode()).isEqualTo(4404);

        handler.broadcast(ProgressEvent.progress(jobId, 1L, 1, 5, false));
        verify(sessionOne, times(1)).sendMessage(any(TextMessage.class));
    }

    @Test
    void closesSessionWhenJobIdIsMissingFromAttributes() throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getAttributes()).thenReturn(Map.of());

        handler.afterConnectionEstablished(session);

        verify(session).close(CloseStatus.BAD_DATA);
    }
}
