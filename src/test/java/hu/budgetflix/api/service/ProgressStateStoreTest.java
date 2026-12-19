package hu.budgetflix.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.progress.ProgressState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressStateStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private ObjectMapper objectMapper;
    private ProgressStateStore store;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        store = new ProgressStateStore(redisTemplate, objectMapper);
    }

    @Test
    void savesStateWithTwentyMinuteTtlAndTombstoneGuard() {
        UUID jobId = UUID.randomUUID();
        ProgressState state = new ProgressState(jobId.toString(), 7L, 5, 25, false, 120.0, 123L);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);

        boolean saved = store.saveIfNotCompleted(jobId, state, Duration.ofMinutes(20));

        assertThat(saved).isTrue();
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(redisTemplate).execute(
                any(RedisScript.class),
                eq(List.of("media:progress:" + jobId, "media:progress:done:" + jobId)),
                payloadCaptor.capture(),
                eq("1200000")
        );
        assertThat(payloadCaptor.getValue().toString())
                .contains("\"completedSegments\":5")
                .contains("\"durationSeconds\":120.0");
    }

    @Test
    void returnsFalseWhenCompletionTombstoneBlocksSave() {
        UUID jobId = UUID.randomUUID();
        ProgressState state = new ProgressState(jobId.toString(), 7L, 5, 25, false, 123L);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(0L);

        boolean saved = store.saveIfNotCompleted(jobId, state, Duration.ofMinutes(20));

        assertThat(saved).isFalse();
    }

    @Test
    void readsExistingStateAndHandlesInvalidJson() {
        UUID jobId = UUID.randomUUID();
        UUID invalidJobId = UUID.fromString("00000000-0000-0000-0000-000000000000");
        ProgressState state = new ProgressState(jobId.toString(), 7L, 5, 25, false, 123L);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("media:progress:" + jobId))
                .thenReturn("{\"jobId\":\"" + jobId + "\",\"movieId\":7,\"completedSegments\":5,\"percentage\":25,\"streamable\":false,\"updatedAt\":123}");
        when(valueOperations.get("media:progress:" + invalidJobId)).thenReturn("bad-json");

        Optional<ProgressState> found = store.find(jobId);
        Optional<ProgressState> invalid = store.find(invalidJobId);

        assertThat(found).contains(state);
        assertThat(invalid).isEmpty();
    }

    @Test
    void completionSetsTombstoneAndDeletesProgressAtomically() {
        UUID jobId = UUID.randomUUID();
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any())).thenReturn(1L);

        store.markCompleted(jobId, Duration.ofMinutes(20));

        verify(redisTemplate).execute(
                any(RedisScript.class),
                eq(List.of("media:progress:" + jobId, "media:progress:done:" + jobId)),
                eq("1200000")
        );
    }

    @Test
    void resetDeletesProgressAndTombstone() {
        UUID jobId = UUID.randomUUID();

        store.reset(jobId);

        verify(redisTemplate).delete(List.of("media:progress:" + jobId, "media:progress:done:" + jobId));
    }
}
