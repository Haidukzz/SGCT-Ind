package br.sgct.common;

import java.time.Instant;
import java.util.List;

/** Resultado do gatilho μ + kσ para todos os postos (exibido no painel). */
public record DiagnosticoCargaMsg(Instant instante, double k, List<Posto> postos) {

    public record Posto(String postoId, String grupo, long carga, double mediaIrmaos,
                        double desvioIrmaos, double limiteCritico, double limiteInferior,
                        boolean sobrecarregado, boolean subcarregado) {
    }
}
