package hu.budgetflix.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "media.progress")
public class ProgressProperties {

    private Duration segmentDuration;
    private int streamableSegments;
    private Duration redisTtl;
}
