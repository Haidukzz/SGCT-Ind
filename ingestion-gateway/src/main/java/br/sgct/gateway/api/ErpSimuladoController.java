package br.sgct.gateway.api;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.gateway.erp.DadosMotorErp;
import br.sgct.gateway.erp.ErpSimulado;
import br.sgct.gateway.servico.ServicoBipagem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Apoio à DEMONSTRAÇÃO: cria motores fictícios no ERP simulado.
 * Não existe na fábrica real: lá os motores vêm do ERP de verdade, e a etiqueta com o QR code
 * é impressa por outro sistema depois da prensagem. O SGCT-Ind só LÊ a etiqueta.
 */
@RestController
@RequestMapping("/api/erp-simulado")
public class ErpSimuladoController {

    private final ErpSimulado erp;
    private final ServicoBipagem bipagem;
    public ErpSimuladoController(ErpSimulado erp, ServicoBipagem bipagem) {
        this.erp = erp;
        this.bipagem = bipagem;
    }

    /** Cria motores esperando na entrada da pintura (para bipar na tela do operador). */
    @PostMapping("/motores")
    public List<DadosMotorErp> criar(@RequestParam(defaultValue = "5") int quantidade,
                                     @RequestParam(required = false) Instant referencia) {
        return erp.gerar(Math.max(1, Math.min(quantidade, 100)), referencia != null ? referencia : Instant.now());
    }

    /**
     * Cadastra um motor específico (para montar exemplos na apresentação). Ex.:
     * {"op":"OP-ATRASADO","produto":"MOT-X","dataEntrega":"2026-11-29T10:00:00Z",
     *  "roteiro":[{"camada":"ACABAMENTO","tinta":"7003","tempoPadraoMin":40}]}
     */
    @PostMapping("/motores/manual")
    public DadosMotorErp cadastrar(@RequestBody DadosMotorErp dados) {
        return erp.cadastrar(dados);
    }

    /** Motores ainda não bipados. */
    @GetMapping("/motores")
    public List<ErpSimulado.MotorCatalogo> aguardando() {
        return erp.aguardandoBipagem();
    }

    /** Atalho da demo: cria motores e já "bipa" todos (como se o operador tivesse lido os QR). */
    @PostMapping("/chegada")
    public List<OrdemPinturaMsg> chegada(@RequestParam(defaultValue = "5") int quantidade,
                                         @RequestParam(required = false) Instant referencia) {
        Instant agora = referencia != null ? referencia : Instant.now();
        return erp.gerar(Math.max(1, Math.min(quantidade, 100)), agora).stream()
                .map(m -> bipagem.bipar(m.op(), agora).ordem())
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** Demonstração da contingência: derruba ({@code true}) ou religa ({@code false}) o ERP simulado. */
    @PostMapping("/queda/{fora}")
    public java.util.Map<String, Object> queda(@PathVariable boolean fora) {
        erp.simularQueda(fora);
        if (!fora) bipagem.reprocessarPendentes();       // ao religar, já reenvia o que ficou guardado
        return java.util.Map.of("erpForaDoAr", fora, "pendentes", bipagem.pendentes());
    }
}
