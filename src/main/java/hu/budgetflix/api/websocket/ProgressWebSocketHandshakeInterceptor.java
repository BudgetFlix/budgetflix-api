package hu.budgetflix.api.websocket;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import java.util.UUID;

@Component
public class ProgressWebSocketHandshakeInterceptor implements HandshakeInterceptor {

    public static final String JOB_ID_ATTRIBUTE = "jobId";
    private static final String PATH_PREFIX = "/ws/progress/";

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        String path = request.getURI().getPath();
        if (path == null || !path.startsWith(PATH_PREFIX)) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        String rawJobId = path.substring(PATH_PREFIX.length());
        if (rawJobId.endsWith("/")) {
            rawJobId = rawJobId.substring(0, rawJobId.length() - 1);
        }
        if (rawJobId.isEmpty() || rawJobId.contains("/")) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        UUID jobId;
        try {
            jobId = UUID.fromString(rawJobId);
        } catch (IllegalArgumentException e) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        attributes.put(JOB_ID_ATTRIBUTE, jobId);
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
    }
}
