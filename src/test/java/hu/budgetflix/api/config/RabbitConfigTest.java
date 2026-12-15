package hu.budgetflix.api.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitConfigTest {

    @Test
    void progressQueueIsBuiltFromConfiguredValues() {
        QueueProperties properties = new QueueProperties();
        QueueProperties.Progress progress = properties.getProgress();
        progress.setName("configured.progress");
        progress.setType("classic");
        progress.setMessageTtl(1234);
        progress.setMaxLength(4321);
        progress.setOverflow("drop-head");
        progress.setDurable(false);

        Queue queue = new RabbitConfig().progressQueue(properties);

        assertThat(queue.getName()).isEqualTo("configured.progress");
        assertThat(queue.isDurable()).isFalse();
        assertThat(queue.getArguments())
                .containsEntry("x-queue-type", "classic")
                .containsEntry("x-message-ttl", 1234)
                .containsEntry("x-max-length", 4321)
                .containsEntry("x-overflow", "drop-head");
    }
}
