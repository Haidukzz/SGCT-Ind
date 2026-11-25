package br.sgct.common.seguranca;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Quem pode fazer o quê, por chave de API no cabeçalho {@code X-API-Key}.
 *
 * <p>Regras simples, de propósito (protótipo de chão de fábrica, rede interna):
 * <ul>
 *   <li>Leituras (GET, HEAD) e o "pré-voo" do navegador (OPTIONS) são livres: o painel da TV só lê.</li>
 *   <li>Comandos (POST, PUT, PATCH, DELETE) exigem uma chave aceita para aquele caminho.</li>
 *   <li>Chave vazia na configuração = proteção desligada para aquele perfil (só para desenvolvimento).</li>
 * </ul>
 * A comparação usa {@link MessageDigest#isEqual}, que leva o mesmo tempo para qualquer chave errada
 * (não dá para descobrir a chave medindo o tempo de resposta).
 */
public final class RegrasAcesso {

    public static final String CABECALHO = "X-API-Key";

    /** Uma regra: comandos em caminhos que começam com {@code prefixo} aceitam qualquer uma das {@code chaves}. */
    public record Regra(String prefixo, Set<String> chaves) {
    }

    private final List<Regra> regras = new ArrayList<>();

    /** Acrescenta uma regra. As mais específicas devem vir primeiro (vale a primeira que casar). */
    public RegrasAcesso exigir(String prefixo, String... chaves) {
        Set<String> validas = new java.util.HashSet<>();
        for (String c : chaves) if (c != null && !c.isBlank()) validas.add(c.trim());
        regras.add(new Regra(prefixo, Set.copyOf(validas)));
        return this;
    }

    /** @return true se a requisição pode seguir */
    public boolean permite(String metodo, String caminho, String chaveRecebida) {
        if (!ehComando(metodo)) return true;
        for (Regra r : regras) {
            if (!caminho.startsWith(r.prefixo())) continue;
            if (r.chaves().isEmpty()) return true;                       // perfil sem chave configurada
            if (chaveRecebida == null) return false;
            byte[] recebida = chaveRecebida.trim().getBytes(StandardCharsets.UTF_8);
            boolean ok = false;
            for (String c : r.chaves()) ok |= MessageDigest.isEqual(recebida, c.getBytes(StandardCharsets.UTF_8));
            return ok;
        }
        return true;                                                     // caminho sem regra
    }

    /** Alguma regra ficou sem chave? (o serviço avisa no log ao subir) */
    public boolean algumaDesligada() {
        return regras.stream().anyMatch(r -> r.chaves().isEmpty());
    }

    private static boolean ehComando(String metodo) {
        return switch (metodo) {
            case "POST", "PUT", "PATCH", "DELETE" -> true;
            default -> false;
        };
    }
}
