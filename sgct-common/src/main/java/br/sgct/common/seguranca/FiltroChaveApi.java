package br.sgct.common.seguranca;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Filtro HTTP que aplica as {@link RegrasAcesso}. Cada serviço registra o seu como um bean
 * ({@code @Bean Filter}); o Spring Boot o coloca na frente de todas as requisições.
 */
public class FiltroChaveApi extends HttpFilter {

    private final RegrasAcesso regras;

    public FiltroChaveApi(RegrasAcesso regras) {
        this.regras = regras;
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        if (regras.permite(req.getMethod(), req.getRequestURI(), req.getHeader(RegrasAcesso.CABECALHO))) {
            chain.doFilter(req, resp);
            return;
        }
        // O painel roda em outra porta: sem este cabeçalho o navegador esconderia o 401 do JavaScript.
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        resp.setContentType("application/problem+json");
        resp.getWriter().write("{\"status\":401,\"title\":\"Chave de acesso ausente ou inválida\","
                + "\"detail\":\"Envie o cabeçalho " + RegrasAcesso.CABECALHO + " com a chave do perfil.\"}");
    }
}
