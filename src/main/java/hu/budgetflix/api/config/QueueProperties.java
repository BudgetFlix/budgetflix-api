package hu.budgetflix.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Component
@Setter
@ConfigurationProperties(prefix = "queues")
public class QueueProperties {

    private String upload;
    private String uploadRetry;
    private Progress progress = new Progress();

    @Getter
    @Setter
    public static class Progress {
        private String name;
        private String type;
        private Integer messageTtl;
        private Integer maxLength;
        private String overflow;
        private Boolean durable;
    }


}
