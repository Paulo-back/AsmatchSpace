package com.projeto.AsmatchSpace.app.exception;


import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.stream.Collectors;
import org.springframework.security.core.AuthenticationException;
@RestControllerAdvice
public class TratadorDeErros {

    /** Código do PostgreSQL para valor repetido em coluna única. */
    private static final String VALOR_DUPLICADO = "23505";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrosPadroes> tratarErroValidacao(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        String mensagem = ex.getFieldErrors()
                .stream()
                .map(erro -> erro.getDefaultMessage())
                .collect(Collectors.joining(", "));

        ErrosPadroes erro = new ErrosPadroes(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Erro de validação",
                mensagem,
                request.getRequestURI()
        );

        return ResponseEntity.badRequest().body(erro);
    }

    @ExceptionHandler(ValidacaoException.class)
    public ResponseEntity<ErrosPadroes> tratarValidacaoCustom(
            ValidacaoException ex,
            HttpServletRequest request) {

        ErrosPadroes erro = new ErrosPadroes(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Erro de validação",
                ex.getMessage(),
                request.getRequestURI()
        );

        return ResponseEntity.badRequest().body(erro);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrosPadroes> tratarErroAutenticacao(
            AuthenticationException ex,
            HttpServletRequest request) {

        ErrosPadroes erro = new ErrosPadroes(
                LocalDateTime.now(),
                HttpStatus.UNAUTHORIZED.value(),
                "Falha na autenticação",
                "Email ou senha incorretos",
                request.getRequestURI()
        );

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(erro);
    }

    @ExceptionHandler(ContaDesativadaException.class)
    public ResponseEntity<ErrosPadroes> tratarContaDesativada(
            ContaDesativadaException ex,
            HttpServletRequest request) {

        ErrosPadroes erro = new ErrosPadroes(
                LocalDateTime.now(),
                HttpStatus.FORBIDDEN.value(),
                "Conta desativada",
                ex.getMessage(),
                request.getRequestURI()
        );

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(erro);
    }

    @ExceptionHandler(MuitasTentativasException.class)
    public ResponseEntity<ErrosPadroes> tratarMuitasTentativas(
            MuitasTentativasException ex,
            HttpServletRequest request) {

        ErrosPadroes erro = new ErrosPadroes(
                LocalDateTime.now(),
                HttpStatus.TOO_MANY_REQUESTS.value(),
                "Muitas tentativas",
                ex.getMessage(),
                request.getRequestURI()
        );

        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(erro);
    }

    @ExceptionHandler(NaoEncontradoException.class)
    public ResponseEntity<ErrosPadroes> tratarNaoEncontrado(
            NaoEncontradoException ex,
            HttpServletRequest request) {

        return responder(HttpStatus.NOT_FOUND, "Não encontrado", ex.getMessage(), request);
    }

    @ExceptionHandler(AcessoNegadoException.class)
    public ResponseEntity<ErrosPadroes> tratarAcessoNegado(
            AcessoNegadoException ex,
            HttpServletRequest request) {

        return responder(HttpStatus.FORBIDDEN, "Acesso negado", ex.getMessage(), request);
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<ErrosPadroes> tratarConflito(
            ConflitoException ex,
            HttpServletRequest request) {

        return responder(HttpStatus.CONFLICT, "Conflito", ex.getMessage(), request);
    }

    /** Dois pedidos simultâneos passam pela checagem, e o banco barra o segundo. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrosPadroes> tratarViolacaoNoBanco(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {

        if (!(ex.getMostSpecificCause() instanceof SQLException causa)
                || !VALOR_DUPLICADO.equals(causa.getSQLState())) {
            throw ex; // não é duplicidade: continua sendo erro interno
        }

        String detalhe = String.valueOf(causa.getMessage());
        String mensagem = detalhe.contains("clientes_email_key") || detalhe.contains("usuarios_login_unico")
                ? "E-mail já cadastrado"
                : detalhe.contains("clientes_cpf_key") ? "CPF já cadastrado"
                : "Este registro já existe";
        return responder(HttpStatus.CONFLICT, "Conflito", mensagem, request);
    }

    private ResponseEntity<ErrosPadroes> responder(
            HttpStatus status, String erro, String mensagem, HttpServletRequest request) {

        return ResponseEntity.status(status).body(new ErrosPadroes(
                LocalDateTime.now(), status.value(), erro, mensagem, request.getRequestURI()));
    }
}
