package br.sgct.engine.api;

import br.sgct.common.EstadoFabricaMsg;
import br.sgct.core.regras.TipoRegra;
import br.sgct.engine.dominio.MotorPintura;
import br.sgct.engine.dominio.MotorPinturaRepository;
import br.sgct.engine.dominio.StatusMotor;
import br.sgct.engine.servico.MotorSequenciamento;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** API REST do Engine, usada pelo painel e para consultas. */
@RestController
@RequestMapping("/api")
public class FabricaController {

    private final MotorSequenciamento motor;
    private final MotorPinturaRepository motores;

    public FabricaController(MotorSequenciamento motor, MotorPinturaRepository motores) {
        this.motor = motor;
        this.motores = motores;
    }

    /** Matriz de alocação atual (mesmo conteúdo publicado no Kafka). */
    @GetMapping("/estado")
    public EstadoFabricaMsg estado() {
        return motor.estadoAtual();
    }

    /** Simula uma parada de cabine (ex.: falta de operador, manutenção). */
    @PostMapping("/postos/{id}/parar")
    public ResponseEntity<Map<String, Object>> parar(@PathVariable String id) {
        return motor.definirParada(id, true)
                ? ResponseEntity.ok(Map.of("cabine", id, "parada", true))
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/postos/{id}/liberar")
    public ResponseEntity<Map<String, Object>> liberar(@PathVariable String id) {
        return motor.definirParada(id, false)
                ? ResponseEntity.ok(Map.of("cabine", id, "parada", false))
                : ResponseEntity.notFound().build();
    }

    /** Gestor manda o motor "furar a fila" ({@code true}) ou desfaz ({@code false}). */
    @PutMapping("/motores/{op}/urgente/{ligado}")
    public ResponseEntity<Map<String, Object>> urgente(@PathVariable String op, @PathVariable boolean ligado) {
        return motor.definirUrgente(op, ligado)
                ? ResponseEntity.ok(Map.of("op", op, "urgente", ligado))
                : ResponseEntity.notFound().build();
    }

    /** Troca a regra de prioridade em tempo de execução: FIFO, MANUAL, SPT, EDD, PJ ou ATCS. */
    @PutMapping("/regra/{tipo}")
    public Map<String, String> trocarRegra(@PathVariable TipoRegra tipo) {
        motor.trocarRegra(tipo);
        return Map.of("regra", tipo.name());
    }

    /** Liga/desliga a análise "compensa trocar a tinta agora?". */
    @PutMapping("/analise-troca/{ligada}")
    public Map<String, Boolean> analiseTroca(@PathVariable boolean ligada) {
        motor.definirAnaliseTroca(ligada);
        return Map.of("analiseTroca", ligada);
    }

    /** Demonstração: adianta o relógio da fábrica para ver as cabines trabalhando (1 a 480 min). */
    @PostMapping("/tempo/avancar")
    public ResponseEntity<Map<String, Object>> avancarTempo(@RequestParam long minutos) {
        if (minutos < 1 || minutos > MotorSequenciamento.MAX_AVANCO_MIN) {
            return ResponseEntity.badRequest().body(Map.of("erro",
                    "Avance entre 1 e " + MotorSequenciamento.MAX_AVANCO_MIN + " minutos"));
        }
        return ResponseEntity.ok(Map.of("minutos", minutos, "minutoFabrica", motor.avancarTempo(minutos)));
    }

    /** Motores por status (máx. 200, ordenados pela data de entrega). */
    @GetMapping("/motores")
    public List<MotorPintura> motores(@RequestParam(defaultValue = "NA_FILA") StatusMotor status) {
        return motores.findTop200ByStatusOrderByDataEntregaAsc(status);
    }
}
