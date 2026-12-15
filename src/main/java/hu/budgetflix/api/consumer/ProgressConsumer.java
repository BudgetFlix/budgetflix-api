package hu.budgetflix.api.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.message.ProgressMessage;
import hu.budgetflix.api.service.ProgressService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ProgressConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(ProgressConsumer.class);

    private final ObjectMapper objectMapper;
    private final ProgressService progressService;

    public ProgressConsumer(ObjectMapper objectMapper, ProgressService progressService) {
        this.objectMapper = objectMapper;
        this.progressService = progressService;
    }

    @RabbitListener(queues = "#{progressQueue.name}")
    public void consume(Message message) {
        try {
            if (message == null || message.getMessageProperties() == null) {
                LOG.debug("Ignoring progress message without AMQP properties");
                return;
            }

            String correlationId = message.getMessageProperties().getCorrelationId();
            if (correlationId == null || correlationId.isBlank()) {
                LOG.debug("Ignoring progress message without correlation_id");
                return;
            }

            UUID jobId;
            try {
                jobId = UUID.fromString(correlationId);
            } catch (IllegalArgumentException e) {
                LOG.debug("Ignoring progress message with invalid correlation_id '{}'", correlationId);
                return;
            }

            byte[] body = message.getBody();
            if (body == null || body.length == 0) {
                LOG.debug("Ignoring empty progress message for job {}", jobId);
                return;
            }

            ProgressMessage progressMessage = objectMapper.readValue(body, ProgressMessage.class);
            if (progressMessage == null || progressMessage.c() == null || progressMessage.c() <= 0) {
                LOG.debug("Ignoring progress message with invalid segment count for job {}", jobId);
                return;
            }

            progressService.handleProgress(jobId, progressMessage.c());
        } catch (Exception e) {
            LOG.debug("Ignoring invalid progress message: {}", e.getMessage());
        }
    }
}
