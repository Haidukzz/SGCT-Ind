package br.sgct.gateway.api;

import br.sgct.gateway.servico.ResultadoBipagem;
import br.sgct.gateway.servico.ServicoBipagem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Endpoint chamado pela tela do operador quando ele bipa o QR code do motor.
 * Ex.: POST /api/bipagem  {"codigo": "OP-191030-001"}
 *
 * <p>202 = aceito: {@code situacao} diz se já foi para a fila (ENVIADO) ou se ficou guardado porque o
 * ERP está fora do ar (PENDENTE_ERP). Erros: 400 código inválido, 404 não existe no ERP, 409 já bipado.
 */
@RestController
@RequestMapping("/api/bipagem")
public class BipagemController {

    /** @param momento horário da fábrica (opcional; a demo usa relógio acelerado) */
    public record BipagemRequest(String codigo, Instant momento) {
    }

    private final ServicoBipagem servico;

    public BipagemController(ServicoBipagem servico) {
        this.servico = servico;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResultadoBipagem bipar(@RequestBody BipagemRequest req) {
        return servico.bipar(req.codigo(), req.momento() != null ? req.momento() : Instant.now());
    }

    /** OPs bipadas com o ERP fora do ar, esperando reenvio automático. */
    @GetMapping("/pendentes")
    public List<String> pendentes() {
        return servico.pendentes();
    }
}
