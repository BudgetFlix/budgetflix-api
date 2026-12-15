package hu.budgetflix.api.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.progress.ProgressEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressWebSocketHandlerTest {

    @Mock
    private WebSocketSession sessionOne;

    @Mock
    private WebSocketSession sessionTwo;

    private ObjectMapper objectMapper;
    private ProgressWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        handler = new ProgressWebSocketHandler(objectMapper);
    }

    @Test
    void broadcastsJsonProgressUpdatesToOpenSessionsOnly() throws Exception {
        when(sessionOne.getId()).thenReturn("one");
        when(sessionTwo.getId()).thenReturn("two");
        when(sessionOne.isOpen()).thenReturn(true);
        when(sessionTwo.isOpen()).thenReturn(true);

        handler.afterConnectionEstablished(sessionOne);
        handler.afterConnectionEstablished(sessionTwo);

        UUID jobOne = UUID.randomUUID();
        UUID jobTwo = UUID.randomUUID();
        handler.broadcast(new ProgressEvent(jobOne, 1L, 12, 60, false));
        handler.broadcast(new ProgressEvent(jobTwo, 2L, 20, 100, true));

        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(sessionOne, times(2)).sendMessage(messageCaptor.capture());
        verify(sessionTwo, times(2)).sendMessage(any(TextMessage.class));

        JsonNode second = objectMapper.readTree(messageCaptor.getAllValues().get(1).getPayload());
        assertThat(second.get("jobId").asText()).isEqualTo(jobTwo.toString());
        assertThat(second.get("movieId").asLong()).isEqualTo(2L);
        assertThat(second.get("completedSegments").asInt()).isEqualTo(20);
        assertThat(second.get("percentage").asInt()).isEqualTo(100);
        assertThat(second.get("streamable").asBoolean()).isTrue();

        handler.afterConnectionClosed(sessionOne, CloseStatus.NORMAL);
        handler.broadcast(new ProgressEvent(jobOne, 1L, 13, 65, false));

        verify(sessionOne, times(2)).sendMessage(any(TextMessage.class));
        verify(sessionTwo, times(3)).sendMessage(any(TextMessage.class));
    }
}
