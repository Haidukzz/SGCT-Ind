package br.sgct.telemetria.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mantém as conexões WebSocket abertas e faz o "broadcast" das mensagens.
 *
 * <p>Cada mensagem enviada ao navegador é um envelope JSON: {"tipo": "...", "dados": {...}}.
 * Quem conecta recebe imediatamente o último estado conhecido (não precisa esperar o próximo ciclo).
 *
 * <p>{@link ConcurrentWebSocketSessionDecorator}: uma sessão WebSocket não aceita
 * dois envios ao mesmo tempo; o decorator enfileira os envios com segurança.
 */
@Component
public class TelemetriaWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(TelemetriaWebSocketHandler.class);
    private static final int MAX_EVENTOS_CACHE = 40;

    private final Map<String, WebSocketSession> sessoes = new ConcurrentHashMap<>();
    private final Map<String, String> ultimoPorTipo = new ConcurrentHashMap<>();
    private final Deque<String> ultimosEventos = new ArrayDeque<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        WebSocketSession segura = new ConcurrentWebSocketSessionDecorator(session, 5_000, 512 * 1024);
        sessoes.put(session.getId(), segura);
        ultimoPorTipo.values().forEach(m -> enviar(segura, m));
        List<String> eventos;
        synchronized (ultimosEventos) {
            eventos = new ArrayList<>(ultimosEventos);
        }
        eventos.forEach(m -> enviar(segura, m));
        log.info("Painel conectado ({} sessões)", sessoes.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessoes.remove(session.getId());
    }

    /**
     * Envia a todos os painéis.
     *
     * @param tipo        ESTADO, DIAGNOSTICO, TRANSBORDO ou EVENTO
     * @param jsonDados   JSON já serializado vindo do Kafka
     * @param guardarUltimo true para estados (substituem o anterior); false para eventos (acumulam)
     */
    public void transmitir(String tipo, String jsonDados, boolean guardarUltimo) {
        String envelope = "{\"tipo\":\"" + tipo + "\",\"dados\":" + jsonDados + "}";
        if (guardarUltimo) {
            ultimoPorTipo.put(tipo, envelope);
        } else {
            synchronized (ultimosEventos) {
                ultimosEventos.addLast(envelope);
                while (ultimosEventos.size() > MAX_EVENTOS_CACHE) ultimosEventos.removeFirst();
            }
        }
        sessoes.values().forEach(s -> enviar(s, envelope));
    }

    private void enviar(WebSocketSession sessao, String mensagem) {
        if (!sessao.isOpen()) return;
        try {
            sessao.sendMessage(new TextMessage(mensagem));
        } catch (IOException | IllegalStateException e) {
            log.debug("Falha ao enviar para sessão {}: {}", sessao.getId(), e.getMessage());
        }
    }
}
