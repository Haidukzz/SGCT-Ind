package br.sgct.engine.api;

import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.simulacao.Cenario;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.core.simulacao.ValidacaoComparativa;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Executa o modelo de validação analítica (simulação comparativa) sob demanda.
 * Ex.: GET /api/validacao/tabela?motores=1200&replicacoes=10
 */
@RestController
@RequestMapping("/api/validacao")
public class ValidacaoController {

    private final ConfiguracaoFabrica configuracao;

    public ValidacaoController(ConfiguracaoFabrica configuracao) {
        this.configuracao = configuracao;
    }

    @GetMapping
    public ValidacaoComparativa.Relatorio executar(@RequestParam(defaultValue = "1200") int motores,
                                                   @RequestParam(defaultValue = "42") long semente,
                                                   @RequestParam(defaultValue = "10") int replicacoes) {
        return rodar(motores, semente, replicacoes);
    }

    /** Mesma validação, como tabela de texto (fácil de mostrar na banca). */
    @GetMapping(value = "/tabela", produces = MediaType.TEXT_PLAIN_VALUE)
    public String tabela(@RequestParam(defaultValue = "1200") int motores,
                         @RequestParam(defaultValue = "42") long semente,
                         @RequestParam(defaultValue = "10") int replicacoes) {
        return rodar(motores, semente, replicacoes).comoTabela();
    }

    private ValidacaoComparativa.Relatorio rodar(int motores, long semente, int replicacoes) {
        int n = Math.max(10, Math.min(motores, 5000));        // limites para não travar o serviço
        int r = Math.max(1, Math.min(replicacoes, 30));
        return new ValidacaoComparativa(configuracao, ParametrosBalanceamento.padrao())
                .executar(ValidacaoComparativa.Parametros.padrao().com(n, semente, r), Cenario.padrao());
    }
}
