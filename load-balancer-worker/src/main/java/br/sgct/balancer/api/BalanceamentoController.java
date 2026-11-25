package br.sgct.balancer.api;

import br.sgct.balancer.servico.ServicoBalanceamento;
import br.sgct.common.DiagnosticoCargaMsg;
import br.sgct.core.balanceamento.ParametrosBalanceamento;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class BalanceamentoController {

    private final ServicoBalanceamento servico;

    public BalanceamentoController(ServicoBalanceamento servico) {
        this.servico = servico;
    }

    @GetMapping("/parametros")
    public ParametrosBalanceamento parametros() {
        return servico.parametros();
    }

    /** Ex.: PUT /api/parametros {"k":1.5,"margemMinima":30,"maxMovimentos":20,"penalidadeParada":150} */
    @PutMapping("/parametros")
    public ResponseEntity<?> atualizar(@RequestBody ParametrosBalanceamento novos) {
        try {
            servico.atualizarParametros(new ParametrosBalanceamento(novos.k(), novos.margemMinima(),
                    novos.maxMovimentos(), novos.penalidadeParada()));
            return ResponseEntity.ok(servico.parametros());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping("/diagnostico")
    public ResponseEntity<DiagnosticoCargaMsg> diagnostico() {
        DiagnosticoCargaMsg d = servico.ultimoDiagnostico();
        return d == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(d);
    }
}
