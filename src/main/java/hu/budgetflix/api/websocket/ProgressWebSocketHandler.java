package hu.budgetflix.api.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import hu.budgetflix.api.model.dto.progress.ProgressErrorEvent;
import hu.budgetflix.api.model.dto.progress.ProgressEvent;
import hu.budgetflix.api.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ProgressWebSocketHandler extends TextWebSocketHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProgressWebSocketHandler.class);
    static final CloseStatus JOB_NOT_FOUND_STATUS = new CloseStatus(4404, "Job not found");

    private final ObjectMapper objectMapper;
    private final JobRepository jobRepository;
    private final Map<UUID, Set<WebSocketSession>> sessionsByJob = new ConcurrentHashMap<>();

    public ProgressWebSocketHandler(ObjectMapper objectMapper, JobRepository jobRepository) {
        this.objectMapper = objectMapper;
        this.jobRepository = jobRepository;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        UUID jobId = jobId(session);
        if (jobId == null) {
            closeSession(session, CloseStatus.BAD_DATA);
            return;
        }

        if (!jobRepository.existsById(jobId)) {
            sendError(session, jobId, "Job not found");
            closeSession(session, JOB_NOT_FOUND_STATUS);
            return;
        }

        sessionsByJob.computeIfAbsent(jobId, id -> ConcurrentHashMap.newKeySet()).add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        removeSession(session);
        if (session.isOpen()) {
            closeSession(session, CloseStatus.SERVER_ERROR);
        }
    }

    public void broadcast(ProgressEvent event) {
        if (event == null || event.jobId() == null) {
            return;
        }

        Set<WebSocketSession> sessions = sessionsByJob.get(event.jobId());
        if (sessions == null || sessions.isEmpty()) {
            return;
        }

        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            LOG.warn("Failed to serialize progress event for job {}", event.jobId(), e);
            return;
        }

        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                removeSession(event.jobId(), session);
                continue;
            }

            if (!sendPayload(session, payload)) {
                removeSession(event.jobId(), session);
            }
        }
    }

    private void sendError(WebSocketSession session, UUID jobId, String message) {
        try {
            sendPayload(session, objectMapper.writeValueAsString(ProgressErrorEvent.error(jobId, message)));
        } catch (JsonProcessingException e) {
            LOG.warn("Failed to serialize progress error for job {}", jobId, e);
        }
    }

    private boolean sendPayload(WebSocketSession session, String payload) {
        try {
            TextMessage message = new TextMessage(payload);
            synchronized (session) {
                session.sendMessage(message);
            }
            return true;
        } catch (Exception e) {
            LOG.debug("Failed to send WebSocket message to session {}", session.getId(), e);
            return false;
        }
    }

    private void closeSession(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException e) {
            LOG.debug("Failed to close WebSocket session {}", session.getId(), e);
        }
    }

    private void removeSession(WebSocketSession session) {
        UUID jobId = jobId(session);
        if (jobId != null) {
            removeSession(jobId, session);
        }
    }

    private void removeSession(UUID jobId, WebSocketSession session) {
        Set<WebSocketSession> sessions = sessionsByJob.get(jobId);
        if (sessions == null) {
            return;
        }
        sessions.remove(session);
        if (sessions.isEmpty()) {
            sessionsByJob.remove(jobId, sessions);
        }
    }

    private UUID jobId(WebSocketSession session) {
        if (session.getAttributes() == null) {
            return null;
        }
        Object value = session.getAttributes().get(ProgressWebSocketHandshakeInterceptor.JOB_ID_ATTRIBUTE);
        return value instanceof UUID jobId ? jobId : null;
    }
}
