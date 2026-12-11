package br.com.credpay.transacoes.api;

import br.com.credpay.transacoes.application.ConflitoIdempotenciaException;
import br.com.credpay.transacoes.application.CotaContaExcedidaException;
import br.com.credpay.transacoes.application.EstornoNaoPermitidoException;
import br.com.credpay.transacoes.application.PagamentoNaoEncontradoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {PagamentoController.class, ChaveApiController.class,
        WebhookContaController.class})
class PagamentoExceptionHandler extends CorpoJsonLimitadoAdvice {

    @ExceptionHandler(RequisicaoPagamentoInvalidaException.class)
    ProblemDetail requisicaoInvalida(RequisicaoPagamentoInvalidaException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail corpoIlegivel(HttpMessageNotReadableException exception) {
        // Sem repetir a mensagem do parser, que pode citar o conteúdo enviado.
        if (exception.getCause() != null && exception.getMostSpecificCause()
                instanceof RequisicaoPagamentoInvalidaException invalida) {
            return requisicaoInvalida(invalida);
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Envie um objeto JSON válido.");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ProblemDetail semCabecalho(MissingRequestHeaderException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Informe o cabeçalho " + exception.getHeaderName() + ".");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail identificadorInvalido() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "identificador deve ser um UUID");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail dadosInvalidos(IllegalArgumentException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    @ExceptionHandler(ConflitoIdempotenciaException.class)
    ProblemDetail conflito(ConflitoIdempotenciaException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(CotaContaExcedidaException.class)
    ProblemDetail cota(CotaContaExcedidaException exception) {
        return CotaProblema.de(exception);
    }

    @ExceptionHandler(EstornoNaoPermitidoException.class)
    ProblemDetail estornoNaoPermitido(EstornoNaoPermitidoException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(PagamentoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(PagamentoNaoEncontradoException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }
}
