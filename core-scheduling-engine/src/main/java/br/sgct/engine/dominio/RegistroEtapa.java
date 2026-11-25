package br.sgct.engine.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Histórico de cada camada pintada: onde, quando, quanto de setup e se foi ajuda. */
@Entity
@Table(name = "historico_etapa")
public class RegistroEtapa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "op_id", nullable = false, length = 40)
    private String opId;

    @Column(nullable = false, length = 20)
    private String camada;

    @Column(nullable = false, length = 20)
    private String tinta;

    @Column(nullable = false, length = 20)
    private String cabine;

    @Column(nullable = false)
    private Instant inicio;

    @Column(nullable = false)
    private Instant fim;

    @Column(name = "setup_min")
    private long setupMin;

    private boolean ajuda;

    protected RegistroEtapa() {
    }

    public RegistroEtapa(String op, String camada, String tinta, String cabine, Instant inicio, Instant fim,
                         long setupMin, boolean ajuda) {
        this.opId = op;
        this.camada = camada;
        this.tinta = tinta;
        this.cabine = cabine;
        this.inicio = inicio;
        this.fim = fim;
        this.setupMin = setupMin;
        this.ajuda = ajuda;
    }

    public Long getId() { return id; }
    public String getOp() { return opId; }
    public String getCamada() { return camada; }
    public String getTinta() { return tinta; }
    public String getCabine() { return cabine; }
    public Instant getInicio() { return inicio; }
    public Instant getFim() { return fim; }
    public long getSetupMin() { return setupMin; }
    public boolean isAjuda() { return ajuda; }
}
