package br.sgct.common.seguranca;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;

/**
 * Filtro HTTP que aplica as {@link RegrasAcesso}. Cada serviço registra o seu como um bean
 * ({@code @Bean Filter}); o Spring Boot o coloca na frente de todas as requisições.
 */
public class FiltroChaveApi extends HttpFilter {

    private final RegrasAcesso regras;
    private final Set<String> origensPermitidas;

    /**
     * @param regras             quais caminhos exigem qual chave
     * @param origensPermitidas  origens (ex.: {@code http://localhost:8084}) que podem ler o 401 no navegador;
     *                           nunca {@code *}: só o painel do SGCT-Ind recebe a resposta de erro
     */
    public FiltroChaveApi(RegrasAcesso regras, Collection<String> origensPermitidas) {
        this.regras = regras;
        this.origensPermitidas = Set.copyOf(origensPermitidas);
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        if (regras.permite(req.getMethod(), req.getRequestURI(), req.getHeader(RegrasAcesso.CABECALHO))) {
            chain.doFilter(req, resp);
            return;
        }
        // O painel roda em outra porta: sem este cabeçalho o navegador esconderia o 401 do JavaScript.
        // Só devolve a origem se ela estiver na lista (nada de "*").
        String origem = req.getHeader("Origin");
        if (origem != null && origensPermitidas.contains(origem)) {
            resp.setHeader("Access-Control-Allow-Origin", origem);
            resp.addHeader("Vary", "Origin");
        }
        resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        resp.setContentType("application/problem+json");
        resp.getWriter().write("{\"status\":401,\"title\":\"Chave de acesso ausente ou inválida\","
                + "\"detail\":\"Envie o cabeçalho " + RegrasAcesso.CABECALHO + " com a chave do perfil.\"}");
    }
}
