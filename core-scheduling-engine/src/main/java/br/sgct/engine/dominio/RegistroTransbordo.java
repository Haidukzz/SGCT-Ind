package br.sgct.engine.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Histórico (auditoria) de cada transbordo aplicado. */
@Entity
@Table(name = "historico_transbordo")
public class RegistroTransbordo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "op_id", nullable = false, length = 40)
    private String opId;

    @Column(name = "posto_origem", nullable = false, length = 40)
    private String postoOrigem;

    @Column(name = "posto_destino", nullable = false, length = 40)
    private String postoDestino;

    @Column(length = 20)
    private String motivo;

    @Column(name = "carga_origem")
    private long cargaOrigem;

    @Column(name = "limite_critico")
    private double limiteCritico;

    @Column(name = "aplicado_em", nullable = false)
    private Instant aplicadoEm;

    protected RegistroTransbordo() {
    }

    public RegistroTransbordo(String opId, String postoOrigem, String postoDestino, String motivo,
                              long cargaOrigem, double limiteCritico, Instant aplicadoEm) {
        this.opId = opId;
        this.postoOrigem = postoOrigem;
        this.postoDestino = postoDestino;
        this.motivo = motivo;
        this.cargaOrigem = cargaOrigem;
        this.limiteCritico = limiteCritico;
        this.aplicadoEm = aplicadoEm;
    }

    public Long getId() { return id; }
    public String getOfId() { return opId; }
    public String getPostoOrigem() { return postoOrigem; }
    public String getPostoDestino() { return postoDestino; }
    public String getMotivo() { return motivo; }
    public long getCargaOrigem() { return cargaOrigem; }
    public double getLimiteCritico() { return limiteCritico; }
    public Instant getAplicadoEm() { return aplicadoEm; }
}
