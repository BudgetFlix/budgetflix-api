package hu.budgetflix.api.config;

import hu.budgetflix.api.websocket.ProgressWebSocketHandshakeInterceptor;
import hu.budgetflix.api.websocket.ProgressWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ProgressWebSocketHandler progressWebSocketHandler;
    private final ProgressWebSocketHandshakeInterceptor progressWebSocketHandshakeInterceptor;

    public WebSocketConfig(
            ProgressWebSocketHandler progressWebSocketHandler,
            ProgressWebSocketHandshakeInterceptor progressWebSocketHandshakeInterceptor
    ) {
        this.progressWebSocketHandler = progressWebSocketHandler;
        this.progressWebSocketHandshakeInterceptor = progressWebSocketHandshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(progressWebSocketHandler, "/ws/progress/**")
                .addInterceptors(progressWebSocketHandshakeInterceptor)
                .setAllowedOriginPatterns("*");
    }
}
