package br.sgct.common;

import java.time.Instant;

/** Comando de transbordo emitido pelo Dynamic Load Balancer Worker. */
public record TransbordoMsg(String opId, String grupo, String postoOrigem, String postoDestino,
                            long cargaOrigem, long cargaDestino, double limiteCritico,
                            String motivo, Instant decididoEm) {
}
