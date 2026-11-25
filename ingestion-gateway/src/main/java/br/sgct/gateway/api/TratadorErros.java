package br.sgct.gateway.api;

import br.sgct.gateway.servico.MotorInvalidoException;
import br.sgct.gateway.servico.MotorJaBipadoException;
import br.sgct.gateway.servico.MotorNaoEncontradoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Converte erros da bipagem em respostas HTTP legíveis (RFC 7807 - Problem Details). */
@RestControllerAdvice
public class TratadorErros {

    @ExceptionHandler(MotorNaoEncontradoException.class)
    public ProblemDetail naoEncontrado(MotorNaoEncontradoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(MotorJaBipadoException.class)
    public ProblemDetail jaBipado(MotorJaBipadoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(MotorInvalidoException.class)
    public ProblemDetail invalido(MotorInvalidoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
