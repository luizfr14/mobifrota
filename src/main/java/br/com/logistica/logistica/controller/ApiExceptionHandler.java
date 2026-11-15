package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.service.ConflitoException;
import br.com.logistica.logistica.service.CredenciaisInvalidasException;
import br.com.logistica.logistica.service.RegraNegocioException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Toda resposta de erro da API segue o formato {"erro": "mensagem legível"}.
 * Cada erro também é registrado no log do backend com método, rota e motivo técnico, para depuração.
 * O corpo da requisição não é registrado (pode conter senha, assinatura ou dados pessoais).
 */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<Map<String, String>> regra(RegraNegocioException e, HttpServletRequest req) {
        LOG.warn("400 {} → regra de negócio: {}", rota(req), e.getMessage());
        return ResponseEntity.badRequest().body(Map.of("erro", e.getMessage()));
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<Map<String, String>> conflitoNegocio(ConflitoException e, HttpServletRequest req) {
        LOG.warn("409 {} → conflito: {}", rota(req), e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("erro", e.getMessage()));
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ResponseEntity<Map<String, String>> credenciais(CredenciaisInvalidasException e, HttpServletRequest req) {
        LOG.warn("401 {} → login do motorista recusado", rota(req)); // sem usuário/senha no log
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("erro", e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> validacao(MethodArgumentNotValidException e, HttpServletRequest req) {
        String mensagem = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining(" "));
        String campos = e.getBindingResult().getFieldErrors().stream().map(f -> f.getField()).distinct().collect(Collectors.joining(", "));
        LOG.warn("400 {} → validação falhou nos campos [{}]: {}", rota(req), campos, mensagem);
        return ResponseEntity.badRequest().body(Map.of("erro", mensagem.isBlank() ? "Dados inválidos." : mensagem));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> jsonInvalido(HttpMessageNotReadableException e, HttpServletRequest req) {
        LOG.warn("400 {} → JSON ilegível: {}", rota(req), causa(e));
        return ResponseEntity.badRequest().body(Map.of("erro", "Dados em formato inválido. Confira os campos preenchidos."));
    }

    /**
     * Erros de integridade do banco, separados pelo código SQLState do PostgreSQL.
     * Antes havia uma única mensagem ("cadastro duplicado") para tudo, o que enganava:
     * um texto longo demais aparecia para o usuário como duplicidade.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflito(DataIntegrityViolationException e, HttpServletRequest req) {
        String sqlState = sqlState(e);
        LOG.warn("{} {} → banco recusou (SQLState {}): {}", "23505".equals(sqlState) || "23503".equals(sqlState) ? 409 : 400, rota(req), sqlState, causa(e));
        return switch (sqlState == null ? "" : sqlState) {
            case "23505" -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("erro", "Já existe um cadastro com esses dados (placa, CPF, CNPJ, CNH, documento ou nome)."));
            case "23503" -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("erro", "O cadastro selecionado não existe mais ou está vinculado a outro registro."));
            case "22001" -> ResponseEntity.badRequest()
                    .body(Map.of("erro", "Um dos valores é maior do que o banco permite guardar. O detalhe foi registrado no log do servidor."));
            case "23502" -> ResponseEntity.badRequest()
                    .body(Map.of("erro", "Falta preencher um campo obrigatório. O detalhe foi registrado no log do servidor."));
            default -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("erro", "O banco de dados recusou a operação. O detalhe foi registrado no log do servidor."));
        };
    }

    private static String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException s && s.getSQLState() != null) return s.getSQLState();
        }
        return null;
    }

    /** Qualquer erro não previsto: registra a pilha completa e devolve uma mensagem neutra (sem detalhes internos). */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> inesperado(Exception e, HttpServletRequest req) throws Exception {
        // Deixa o Spring tratar as exceções que ele já sabe responder (404 de rota, 405, 401/403 de segurança).
        if (e instanceof org.springframework.web.ErrorResponse
                || e instanceof org.springframework.security.access.AccessDeniedException
                || e instanceof org.springframework.security.core.AuthenticationException) throw e;
        LOG.error("500 {} → erro inesperado", rota(req), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("erro", "Erro interno inesperado. O detalhe foi registrado no log do servidor."));
    }

    private static String rota(HttpServletRequest req) {
        return req.getMethod() + " " + req.getRequestURI();
    }

    private static String causa(Throwable e) {
        Throwable c = NestedExceptionUtils.getMostSpecificCause(e);
        String msg = c.getMessage() == null ? c.getClass().getSimpleName() : c.getMessage();
        return msg.length() > 300 ? msg.substring(0, 300) + "…" : msg;
    }
}
