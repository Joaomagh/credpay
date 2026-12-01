package br.com.credpay.transacoes.api;

import br.com.credpay.transacoes.application.ClienteNaoEncontradoException;
import br.com.credpay.transacoes.application.CobrancaNaoEncontradaException;
import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = CobrancaController.class)
class CobrancaExceptionHandler extends CorpoJsonLimitadoAdvice {
    @ExceptionHandler({HttpMessageNotReadableException.class, RequisicaoCobrancaInvalidaException.class})
    ProblemDetail requisicaoInvalida(HttpServletRequest request) {
        if ("GET".equals(request.getMethod())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                    "Use somente situacao (ABERTA, VENCIDA ou PAGA), limite de 1 a 20 e apos UUID, sem repetição.");
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Informe uma chave UUID e somente clienteId, descricao, valor, moeda e vencimento em JSON válido.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail dadosInvalidos(IllegalArgumentException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    @ExceptionHandler(ClienteNaoEncontradoException.class)
    ProblemDetail clienteNaoEncontrado(ClienteNaoEncontradoException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(CobrancaNaoEncontradaException.class)
    ProblemDetail cobrancaNaoEncontrada(CobrancaNaoEncontradaException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ConflitoIdempotenciaException.class)
    ProblemDetail conflito(ConflitoIdempotenciaException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }
}
