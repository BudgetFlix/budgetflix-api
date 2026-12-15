package hu.budgetflix.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.progress.ProgressState;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class ProgressStateStore {

    static final String PROGRESS_KEY_PREFIX = "media:progress:";
    static final String DONE_KEY_PREFIX = "media:progress:done:";

    private static final RedisScript<Long> SAVE_IF_NOT_COMPLETED_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('EXISTS', KEYS[2]) == 1 then return 0 end " +
                    "redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2]) " +
                    "return 1",
            Long.class
    );

    private static final RedisScript<Long> MARK_COMPLETED_SCRIPT = new DefaultRedisScript<>(
            "redis.call('SET', KEYS[2], '1', 'PX', ARGV[1]) " +
                    "redis.call('DEL', KEYS[1]) " +
                    "return 1",
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public ProgressStateStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<ProgressState> find(UUID jobId) {
        String value = redisTemplate.opsForValue().get(progressKey(jobId));
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(value, ProgressState.class));
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }

    public boolean isCompleted(UUID jobId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(doneKey(jobId)));
    }

    public boolean saveIfNotCompleted(UUID jobId, ProgressState state, Duration ttl) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize progress state", e);
        }
        Long result = redisTemplate.execute(
                SAVE_IF_NOT_COMPLETED_SCRIPT,
                List.of(progressKey(jobId), doneKey(jobId)),
                payload,
                String.valueOf(ttl.toMillis())
        );
        return result != null && result == 1L;
    }

    public void markCompleted(UUID jobId, Duration ttl) {
        redisTemplate.execute(
                MARK_COMPLETED_SCRIPT,
                List.of(progressKey(jobId), doneKey(jobId)),
                String.valueOf(ttl.toMillis())
        );
    }

    public void reset(UUID jobId) {
        redisTemplate.delete(List.of(progressKey(jobId), doneKey(jobId)));
    }

    private String progressKey(UUID jobId) {
        return PROGRESS_KEY_PREFIX + jobId;
    }

    private String doneKey(UUID jobId) {
        return DONE_KEY_PREFIX + jobId;
    }
}
