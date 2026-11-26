package br.sgct.telemetria.websocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TelemetriaWebSocketHandler handler;

    public WebSocketConfig(TelemetriaWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Sem setAllowedOrigins: só páginas servidas pelo próprio painel (mesma origem) abrem o WebSocket.
        registry.addHandler(handler, "/ws/telemetria");
    }
}
