package br.sgct.core.balanceamento;

import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gatilho de transbordo de carga (seção 4.2 do relatório).
 *
 * <p>Para cada posto i de um grupo de postos intercambiáveis:
 *
 * <pre>
 *   μ      = carga média dos postos irmãos (ativos, sem contar o próprio i)
 *   σ      = desvio padrão da carga dos irmãos
 *   L_crit = μ + k · σ
 *
 *   Se L_i > L_crit  (e L_i − μ > margemMinima)  →  posto i está sobrecarregado
 *   Se L_i < μ − k·σ (e μ − L_i > margemMinima)  →  posto i está subcarregado
 * </pre>
 *
 * Quando o gatilho dispara, OPs ainda NÃO iniciadas são movidas do fim da fila
 * da cabine sobrecarregada (as menos prioritárias) para a irmã com menor
 * (carga + setup + tempo da OP), que aceite o tipo de tinta, enquanto o
 * movimento melhorar o equilíbrio.
 *
 * <p>Casos especiais:
 * <ul>
 *   <li>posto PARADO (quebra mecânica, falta de operador): não recebe OPs e sua carga
 *       ganha um acréscimo igual à duração esperada da parada; se isso o colocar acima
 *       de μ + kσ, ele cede as PRÓXIMAS OPs da fila (as que mais sofreriam com a espera);</li>
 *   <li>posto SUBCARREGADO (carga abaixo de μ − k·σ, ex.: voltou de uma parada
 *       com a fila vazia): puxa OPs do irmão mais carregado enquanto isso melhorar
 *       o equilíbrio.</li>
 * </ul>
 *
 * <p>Esta classe altera as filas dos objetos recebidos e devolve a lista de
 * transbordos realizados. O Load Balancer Worker usa uma cópia do estado para
 * apenas <i>decidir</i>, e envia os transbordos como comandos ao Engine.
 */
public class BalanceadorCarga {

    public static final String MOTIVO_SOBRECARGA = "SOBRECARGA";
    public static final String MOTIVO_POSTO_PARADO = "POSTO_PARADO";
    public static final String MOTIVO_SUBCARGA = "SUBCARGA";

    private final ParametrosBalanceamento parametros;

    public BalanceadorCarga(ParametrosBalanceamento parametros) {
        this.parametros = parametros;
    }

    public ParametrosBalanceamento parametros() {
        return parametros;
    }

    // =====================================================================
    // Diagnóstico (só calcula, não move nada)
    // =====================================================================

    /** Calcula μ, σ, L_crit e se há sobrecarga para cada posto de um grupo. */
    public List<DiagnosticoPosto> diagnosticar(List<PostoTrabalho> postosDoGrupo, long agora) {
        List<DiagnosticoPosto> resultado = new ArrayList<>();
        for (PostoTrabalho posto : postosDoGrupo) {
            List<Long> cargasIrmaos = new ArrayList<>();
            for (PostoTrabalho irmao : postosDoGrupo) {
                if (irmao != posto && !irmao.parado()) {
                    cargasIrmaos.add(irmao.carga(agora));
                }
            }
            long carga = cargaEfetiva(posto, agora);
            double mu = Estatistica.media(cargasIrmaos);
            double sigma = Estatistica.desvioPadrao(cargasIrmaos);
            double limite = mu + parametros.k() * sigma;
            double limiteInferior = mu - parametros.k() * sigma;

            boolean temIrmaos = !cargasIrmaos.isEmpty();
            boolean sobrecarregado = temIrmaos
                    && carga > limite
                    && (carga - mu) > parametros.margemMinima();
            boolean subcarregado = !posto.parado() && temIrmaos
                    && carga < limiteInferior
                    && (mu - carga) > parametros.margemMinima();
            resultado.add(new DiagnosticoPosto(posto.id(), carga, mu, sigma, limite, limiteInferior,
                    sobrecarregado, subcarregado));
        }
        return resultado;
    }

    // =====================================================================
    // Balanceamento (decide e aplica os transbordos)
    // =====================================================================

    /**
     * Balanceia todos os postos recebidos (agrupando-os por grupo).
     * Pré-condição: as filas devem estar ordenadas pelo sequenciador
     * (o último da fila é o menos prioritário).
     */
    public List<Transbordo> balancear(List<PostoTrabalho> postos, long agora) {
        Map<String, List<PostoTrabalho>> porGrupo = new LinkedHashMap<>();
        for (PostoTrabalho p : postos) {
            porGrupo.computeIfAbsent(p.grupo(), g -> new ArrayList<>()).add(p);
        }
        List<Transbordo> transbordos = new ArrayList<>();
        for (List<PostoTrabalho> grupo : porGrupo.values()) {
            transbordos.addAll(balancearGrupo(grupo, agora));
        }
        return transbordos;
    }

    /** Balanceia um único grupo de postos irmãos. */
    public List<Transbordo> balancearGrupo(List<PostoTrabalho> grupo, long agora) {
        List<Transbordo> movimentos = new ArrayList<>();

        // 1) Postos ativos ABAIXO do limite inferior μ − k·σ "puxam" trabalho do irmão mais
        //    carregado. É o espelho do gatilho de sobrecarga e cobre o caso em que um posto
        //    volta de uma parada com a fila vazia: com cargas 3000, 3000, 3000 e 0, o σ fica
        //    tão grande que ninguém passa de μ + σ, mas o posto vazio está bem abaixo de μ − σ.
        Set<String> semDoador = new HashSet<>();
        while (movimentos.size() < parametros.maxMovimentos()) {
            DiagnosticoPosto subcarregado = diagnosticar(grupo, agora).stream()
                    .filter(DiagnosticoPosto::subcarregado)
                    .filter(d -> !semDoador.contains(d.postoId()))
                    .min(Comparator.comparingLong(DiagnosticoPosto::carga))
                    .orElse(null);
            if (subcarregado == null) break;
            PostoTrabalho receptor = buscar(grupo, subcarregado.postoId());
            PostoTrabalho doador = null;
            Tarefa t = null;
            for (PostoTrabalho p : maisCarregadosPrimeiro(grupo, receptor, agora)) {
                t = ultimaAceita(p, receptor);
                if (t != null) { doador = p; break; }
            }
            if (t == null || receptor.carga(agora) + receptor.custoInsercaoNoFim(t) >= doador.carga(agora)) {
                semDoador.add(receptor.id());
                continue;
            }
            movimentos.add(mover(t, doador, receptor, agora, subcarregado.limiteInferior(), MOTIVO_SUBCARGA));
        }

        // 2) Postos acima do limite crítico μ + kσ (incluindo postos parados, ver cargaEfetiva).
        Set<String> semMovimentoUtil = new HashSet<>();
        while (movimentos.size() < parametros.maxMovimentos()) {
            DiagnosticoPosto pior = diagnosticar(grupo, agora).stream()
                    .filter(DiagnosticoPosto::sobrecarregado)
                    .filter(d -> !semMovimentoUtil.contains(d.postoId()))
                    .max(Comparator.comparingDouble(d -> d.carga() - d.limiteCritico()))
                    .orElse(null);
            if (pior == null) break;

            PostoTrabalho origem = buscar(grupo, pior.postoId());
            if (origem.fila().isEmpty()) {          // só a OP em execução: não dá para mover
                semMovimentoUtil.add(origem.id());
                continue;
            }
            // Posto ativo: cede a OP menos prioritária (fim da fila).
            // Posto parado: cede a PRÓXIMA da fila, que é a que mais sofreria com a espera.
            Tarefa candidata = origem.parado()
                    ? origem.fila().get(0)
                    : origem.fila().get(origem.fila().size() - 1);
            if (grupo.stream().noneMatch(p -> p != origem && !p.parado() && p.aceita(candidata))) {
                semMovimentoUtil.add(origem.id());   // nenhuma irmã aceita esse tipo de tinta
                continue;
            }
            PostoTrabalho destino = melhorDestino(grupo, origem, candidata, agora);

            // Só move se, depois do movimento (incluindo o setup que a OP vai causar no destino),
            // o destino continuar com menos carga do que a origem tinha.
            if (destino == null
                    || destino.carga(agora) + destino.custoInsercaoNoFim(candidata) >= cargaEfetiva(origem, agora)) {
                semMovimentoUtil.add(origem.id());
                continue;
            }
            String motivo = origem.parado() ? MOTIVO_POSTO_PARADO : MOTIVO_SOBRECARGA;
            movimentos.add(mover(candidata, origem, destino, agora, pior.limiteCritico(), motivo));
        }
        return movimentos;
    }

    // =====================================================================
    // Auxiliares
    // =====================================================================

    /**
     * Carga usada nas comparações. Um posto PARADO recebe uma carga "virtual"
     * extra igual à duração esperada da parada: as OPs dele vão esperar pelo
     * menos isso. Assim a própria regra μ + kσ decide quantas OPs vale a pena
     * transferir, em vez de esvaziar a fila inteira por causa de uma parada curta.
     */
    long cargaEfetiva(PostoTrabalho posto, long agora) {
        return posto.carga(agora) + (posto.parado() ? parametros.penalidadeParada() : 0);
    }

    private Transbordo mover(Tarefa t, PostoTrabalho origem, PostoTrabalho destino,
                             long agora, double limite, String motivo) {
        Transbordo registro = new Transbordo(t.id(), origem.id(), destino.id(),
                cargaEfetiva(origem, agora), destino.carga(agora), limite, motivo);
        origem.remover(t.id());
        destino.adicionar(t);
        return registro;
    }

    /** Irmãs com OPs na fila, da mais carregada para a menos carregada. */
    private List<PostoTrabalho> maisCarregadosPrimeiro(List<PostoTrabalho> grupo, PostoTrabalho excluir, long agora) {
        return grupo.stream()
                .filter(p -> p != excluir && !p.fila().isEmpty())
                .sorted(Comparator.comparingLong((PostoTrabalho p) -> p.carga(agora)).reversed())
                .toList();
    }

    /** A OP menos prioritária (do fim para o começo da fila) que a cabine receptora aceita. */
    private Tarefa ultimaAceita(PostoTrabalho doador, PostoTrabalho receptor) {
        List<Tarefa> fila = doador.fila();
        for (int i = fila.size() - 1; i >= 0; i--) {
            if (receptor.aceita(fila.get(i))) return fila.get(i);
        }
        return null;
    }

    /**
     * Melhor cabine irmã para receber a OP: ativa, que aceite o tipo de tinta, e com
     * menor (carga + setup + tempo da OP). Uma cabine que já vai terminar a fila na
     * mesma cor leva vantagem, porque não paga setup.
     */
    private PostoTrabalho melhorDestino(List<PostoTrabalho> grupo, PostoTrabalho excluir, Tarefa t, long agora) {
        return grupo.stream()
                .filter(p -> p != excluir && !p.parado() && p.aceita(t))
                .min(Comparator.comparingLong((PostoTrabalho p) -> p.carga(agora) + p.custoInsercaoNoFim(t))
                        .thenComparing(PostoTrabalho::id))
                .orElse(null);
    }

    private PostoTrabalho buscar(List<PostoTrabalho> grupo, String id) {
        for (PostoTrabalho p : grupo) {
            if (p.id().equals(id)) return p;
        }
        throw new IllegalArgumentException("Posto não encontrado: " + id);
    }
}
