package br.sgct.gateway.servico;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Agendador da contingência: de tempos em tempos tenta reenviar as bipagens feitas com o ERP fora do ar. */
@Component
public class ReenvioPendentes {

    private final ServicoBipagem bipagem;

    public ReenvioPendentes(ServicoBipagem bipagem) {
        this.bipagem = bipagem;
    }

    @Scheduled(fixedDelayString = "${sgct.gateway.reenvio-pendentes-ms:10000}", initialDelay = 10000)
    public void reenviar() {
        if (!bipagem.pendentes().isEmpty()) bipagem.reprocessarPendentes();
    }
}
