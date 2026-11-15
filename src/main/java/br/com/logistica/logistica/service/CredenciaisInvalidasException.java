package br.com.logistica.logistica.service;

/** Login recusado (HTTP 401). A mensagem nunca revela se o usuário existe. */
public class CredenciaisInvalidasException extends RuntimeException {
    public CredenciaisInvalidasException() { super("Usuário ou senha inválidos."); }
    public CredenciaisInvalidasException(String mensagem) { super(mensagem); }
}
