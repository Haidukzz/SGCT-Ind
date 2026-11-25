package br.sgct.common;

/**
 * Nomes dos tópicos Kafka (o "barramento de eventos" do SGCT-Ind).
 *
 * <pre>
 *  QR ──► Ingestion Gateway (consulta ERP) ──[ops-recebidas]──► Core Scheduling Engine
 *                                                   │  ▲
 *                                [estado-fabrica]◄──┘  │[transbordos]
 *                                   │      │           │
 *                                   ▼      └──► Load Balancer Worker ──[diagnostico-carga]
 *                       Telemetry Dashboard ◄──────────────────────────────┘
 *                         (WebSocket → navegador)        ◄──[eventos]── Engine
 * </pre>
 */
public final class Topicos {

    /** Gateway → Engine: motor bipado, com roteiro consultado no ERP. */
    public static final String OPS_RECEBIDAS = "sgct.ops-recebidas";

    /** Engine → Balancer e Dashboard: fotografia completa das filas e cargas. */
    public static final String ESTADO_FABRICA = "sgct.estado-fabrica";

    /** Balancer → Engine (e Dashboard): comandos de transbordo de OPs. */
    public static final String TRANSBORDOS = "sgct.transbordos";

    /** Balancer → Dashboard: μ, σ e limite crítico de cada posto. */
    public static final String DIAGNOSTICO_CARGA = "sgct.diagnostico-carga";

    /** Engine → Dashboard: acontecimentos do chão de fábrica (log). */
    public static final String EVENTOS = "sgct.eventos";

    private Topicos() {
    }
}
