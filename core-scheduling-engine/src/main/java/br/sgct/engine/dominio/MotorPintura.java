package br.sgct.engine.dominio;

import br.sgct.common.OrdemPinturaMsg;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Registro persistente de um motor no setor de pintura (PostgreSQL).
 *
 * <p>As filas "vivas" ficam em memória no {@code MotorSequenciamento}; o banco guarda o
 * status para consulta, histórico e recuperação após reinício.
 * O roteiro é guardado como texto: "ZINCO:ZN-01:45;INTERMEDIARIO:INT-CINZA:60;ACABAMENTO:5001:50".
 */
@Entity
@Table(name = "motor_pintura", indexes = @Index(name = "idx_motor_status", columnList = "status"))
public class MotorPintura {

    // o atributo se chama opId (op = ordem de produção)
    @Id
    @Column(name = "op_id", length = 40)
    private String opId;

    @Column(nullable = false, length = 40)
    private String produto;

    @Column(nullable = false, length = 500)
    private String roteiro;

    @Column(name = "etapa_atual", nullable = false)
    private int etapaAtual;

    @Column(name = "data_entrega", nullable = false)
    private Instant dataEntrega;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusMotor status;

    @Column(name = "cabine_atual", length = 20)
    private String cabineAtual;

    @Column(name = "bipado_em", nullable = false)
    private Instant bipadoEm;

    @Column(name = "concluido_em")
    private Instant concluidoEm;

    @Column(name = "no_prazo")
    private Boolean noPrazo;

    @Column(length = 20)
    private String origem;

    /** O gestor mandou "furar a fila". */
    @Column(nullable = false)
    private boolean urgente;

    protected MotorPintura() {
    }

    public static MotorPintura bipado(OrdemPinturaMsg msg) {
        MotorPintura m = new MotorPintura();
        m.opId = msg.op();
        m.produto = msg.produto();
        m.roteiro = serializar(msg.roteiro());
        m.etapaAtual = 0;
        m.dataEntrega = msg.dataEntrega();
        m.status = StatusMotor.NA_FILA;
        m.bipadoEm = msg.bipadoEm();
        m.origem = msg.origem();
        return m;
    }

    public static String serializar(List<OrdemPinturaMsg.Etapa> etapas) {
        StringBuilder sb = new StringBuilder();
        for (OrdemPinturaMsg.Etapa e : etapas) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.camada()).append(':').append(e.tinta()).append(':').append(e.tempoPadraoMin());
        }
        return sb.toString();
    }

    public List<OrdemPinturaMsg.Etapa> roteiroEtapas() {
        List<OrdemPinturaMsg.Etapa> etapas = new ArrayList<>();
        for (String parte : roteiro.split(";")) {
            String[] c = parte.split(":");
            etapas.add(new OrdemPinturaMsg.Etapa(c[0], c[1], Long.parseLong(c[2])));
        }
        return etapas;
    }

    public void naFila(String cabine) {
        this.status = StatusMotor.NA_FILA;
        this.cabineAtual = cabine;
    }

    public void pintando(String cabine) {
        this.status = StatusMotor.PINTANDO;
        this.cabineAtual = cabine;
    }

    public void emCura(int proximaEtapa) {
        this.status = StatusMotor.EM_CURA;
        this.etapaAtual = proximaEtapa;
        this.cabineAtual = null;
    }

    public void concluir(Instant instante) {
        this.status = StatusMotor.CONCLUIDO;
        this.cabineAtual = null;
        this.concluidoEm = instante;
        this.noPrazo = !instante.isAfter(dataEntrega);
    }

    public String getOp() { return opId; }
    public String getProduto() { return produto; }
    public String getRoteiro() { return roteiro; }
    public int getEtapaAtual() { return etapaAtual; }
    public Instant getDataEntrega() { return dataEntrega; }
    public StatusMotor getStatus() { return status; }
    public String getCabineAtual() { return cabineAtual; }
    public Instant getBipadoEm() { return bipadoEm; }
    public Instant getConcluidoEm() { return concluidoEm; }
    public Boolean getNoPrazo() { return noPrazo; }
    public String getOrigem() { return origem; }
    public boolean isUrgente() { return urgente; }
    public void setUrgente(boolean urgente) { this.urgente = urgente; }
}
