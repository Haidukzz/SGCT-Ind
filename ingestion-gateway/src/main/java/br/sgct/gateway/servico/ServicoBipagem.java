package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.gateway.erp.ConsultaErp;
import br.sgct.gateway.erp.DadosMotorErp;
import br.sgct.gateway.erp.ErpIndisponivelException;
import br.sgct.gateway.erp.ErpSimulado;
import br.sgct.gateway.erp.OrdemErp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * Fluxo da bipagem: código lido na etiqueta → OP → ordem no ERP → operações de pintura que faltam
 * ({@link InterpretadorOrdem}) → validação → Kafka.
 *
 * <p><b>Contingência:</b> se o ERP estiver fora do ar, a bipagem NÃO é perdida. A OP fica numa fila de
 * pendentes, com o horário em que o motor foi bipado, e é reenviada automaticamente quando o ERP volta
 * ({@link #reprocessarPendentes()}, chamado a cada poucos segundos). O operador não precisa bipar de novo.
 */
@Service
public class ServicoBipagem {

    private static final Logger log = LoggerFactory.getLogger(ServicoBipagem.class);

    private final ConsultaErp erp;
    private final InterpretadorOrdem interpretador;
    private final ValidadorMotor validador;
    private final PublicadorOrdens publicador;
    private final Set<String> bipados = ConcurrentHashMap.newKeySet();
    /** OP → momento da bipagem. Ordenado pela OP só para a listagem ficar estável. */
    private final Map<String, Instant> pendentes = new ConcurrentSkipListMap<>();

    public ServicoBipagem(ConsultaErp erp, InterpretadorOrdem interpretador, ValidadorMotor validador,
                          PublicadorOrdens publicador) {
        this.erp = erp;
        this.interpretador = interpretador;
        this.validador = validador;
        this.publicador = publicador;
    }

    /**
     * @param codigoLido texto lido do QR code
     * @param momento    horário da fábrica no momento da bipagem
     */
    public ResultadoBipagem bipar(String codigoLido, Instant momento) {
        String op = ValidadorMotor.normalizarCodigo(codigoLido);
        if (op.isEmpty()) throw new MotorInvalidoException("QR code vazio");
        if (bipados.contains(op)) throw new MotorJaBipadoException(op);   // leitura repetida do mesmo QR

        Optional<OrdemErp> dados;
        try {
            dados = erp.buscarPorOp(op);
        } catch (ErpIndisponivelException e) {
            pendentes.putIfAbsent(op, momento);                // bipar de novo não duplica
            log.warn("ERP indisponível; OP {} guardada para reenvio ({} pendentes)", op, pendentes.size());
            return ResultadoBipagem.pendente(op);
        }
        return ResultadoBipagem.enviado(enviar(op, dados.orElseThrow(() -> new MotorNaoEncontradoException(op)), momento));
    }

    /**
     * Tenta de novo as bipagens guardadas. Para na primeira falha de ERP (ele continua fora do ar).
     *
     * @return quantas foram enviadas agora
     */
    public int reprocessarPendentes() {
        int enviados = 0;
        for (var p : new ArrayList<>(pendentes.entrySet())) {
            String op = p.getKey();
            try {
                Optional<OrdemErp> dados = erp.buscarPorOp(op);
                pendentes.remove(op);
                if (dados.isEmpty()) {
                    log.warn("OP {} bipada durante a queda do ERP não existe no ERP; descartada", op);
                    continue;
                }
                enviar(op, dados.get(), p.getValue());           // mantém o horário REAL da bipagem
                enviados++;
            } catch (ErpIndisponivelException e) {
                break;
            } catch (RuntimeException e) {
                pendentes.remove(op);                            // dado inválido ou já bipado: não adianta insistir
                log.warn("OP {} pendente descartada: {}", op, e.getMessage());
            }
        }
        if (enviados > 0) log.info("{} bipagens pendentes reenviadas após a volta do ERP", enviados);
        return enviados;
    }

    /** OPs bipadas que esperam o ERP voltar. */
    public List<String> pendentes() {
        return List.copyOf(pendentes.keySet());
    }

    private OrdemPinturaMsg enviar(String op, OrdemErp ordem, Instant momento) {
        if (!bipados.add(op)) throw new MotorJaBipadoException(op);
        try {
            DadosMotorErp dados = interpretador.interpretar(ordem);
            OrdemPinturaMsg msg = validador.validar(dados, momento,
                    erp instanceof ErpSimulado ? "ERP-SIMULADO" : "ERP");
            publicador.publicar(msg);
            if (erp instanceof ErpSimulado simulado) simulado.marcarBipado(op);
            return msg;
        } catch (RuntimeException e) {
            bipados.remove(op);   // permite corrigir no ERP e bipar de novo
            throw e;
        }
    }
}
