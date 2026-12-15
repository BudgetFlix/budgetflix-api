package hu.budgetflix.api.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {



    @Bean
    public Queue uploadQueue(QueueProperties queues) {
        return new Queue(queues.getUpload(), true);
    }

    @Bean
    public Queue uploadRetryQueue(QueueProperties queues) {
        return new Queue(queues.getUploadRetry(), true);
    }

    @Bean
    public Queue progressQueue(QueueProperties queues) {
        QueueProperties.Progress progress = queues.getProgress();
        QueueBuilder builder = Boolean.TRUE.equals(progress.getDurable())
                ? QueueBuilder.durable(progress.getName())
                : QueueBuilder.nonDurable(progress.getName());

        return builder
                .withArgument("x-queue-type", progress.getType())
                .withArgument("x-message-ttl", progress.getMessageTtl())
                .withArgument("x-max-length", progress.getMaxLength())
                .withArgument("x-overflow", progress.getOverflow())
                .build();
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter
    ) {

        RabbitTemplate rabbitTemplate =
                new RabbitTemplate(connectionFactory);

        rabbitTemplate.setMessageConverter(messageConverter);

        return rabbitTemplate;
    }
}
