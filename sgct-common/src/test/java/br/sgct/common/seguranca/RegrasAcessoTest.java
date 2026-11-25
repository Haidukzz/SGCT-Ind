package br.sgct.common.seguranca;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegrasAcessoTest {

    private final RegrasAcesso regras = new RegrasAcesso()
            .exigir("/api/bipagem", "chave-operador", "chave-gestor")
            .exigir("/api/", "chave-gestor");

    @Test
    void leituraEhLivre() {
        assertTrue(regras.permite("GET", "/api/estado", null));
        assertTrue(regras.permite("OPTIONS", "/api/regra/PJ", null));     // pré-voo do navegador
    }

    @Test
    void comandoSemChaveOuComChaveErradaEhBarrado() {
        assertFalse(regras.permite("PUT", "/api/regra/PJ", null));
        assertFalse(regras.permite("PUT", "/api/regra/PJ", "chave-operador"));  // operador não muda a regra
        assertFalse(regras.permite("PUT", "/api/regra/PJ", "chave-gestorX"));
    }

    @Test
    void cadaPerfilNoSeuLugar() {
        assertTrue(regras.permite("PUT", "/api/regra/PJ", "chave-gestor"));
        assertTrue(regras.permite("POST", "/api/bipagem", "chave-operador"));
        assertTrue(regras.permite("POST", "/api/bipagem", " chave-gestor "));
    }

    @Test
    void chaveVaziaDesligaAProtecaoDoPerfil() {
        RegrasAcesso dev = new RegrasAcesso().exigir("/api/", "", null);
        assertTrue(dev.permite("PUT", "/api/regra/PJ", null));
        assertTrue(dev.algumaDesligada());
        assertFalse(regras.algumaDesligada());
    }

    @Test
    void caminhoForaDasRegrasNaoEhAfetado() {
        assertTrue(regras.permite("POST", "/actuator/refresh", null));
    }
}
