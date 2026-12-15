package hu.budgetflix.api.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.service.ProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ProgressConsumerTest {

    @Mock
    private ProgressService progressService;

    private ProgressConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new ProgressConsumer(new ObjectMapper(), progressService);
    }

    @Test
    void consumesValidProgressMessage() {
        UUID jobId = UUID.randomUUID();

        consumer.consume(message(jobId.toString(), "{\"c\":4}"));

        verify(progressService).handleProgress(jobId, 4);
    }

    @Test
    void ignoresMissingCorrelationId() {
        consumer.consume(message(null, "{\"c\":4}"));

        verifyNoInteractions(progressService);
    }

    @Test
    void ignoresInvalidCorrelationId() {
        consumer.consume(message("not-a-uuid", "{\"c\":4}"));

        verifyNoInteractions(progressService);
    }

    @Test
    void ignoresMalformedBody() {
        consumer.consume(message(UUID.randomUUID().toString(), "not-json"));

        verifyNoInteractions(progressService);
    }

    @Test
    void ignoresMissingSegmentCount() {
        consumer.consume(message(UUID.randomUUID().toString(), "{}"));

        verifyNoInteractions(progressService);
    }

    @Test
    void ignoresNonPositiveSegmentCount() {
        consumer.consume(message(UUID.randomUUID().toString(), "{\"c\":0}"));
        consumer.consume(message(UUID.randomUUID().toString(), "{\"c\":-2}"));

        verifyNoInteractions(progressService);
    }

    private Message message(String correlationId, String body) {
        MessageProperties properties = new MessageProperties();
        properties.setCorrelationId(correlationId);
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }
}
