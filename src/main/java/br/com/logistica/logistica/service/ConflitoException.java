package br.com.logistica.logistica.service;

/** Operação recusada porque o registro está em uso ou em um estado que não permite a alteração (HTTP 409). */
public class ConflitoException extends RuntimeException {
    public ConflitoException(String mensagem) { super(mensagem); }
}
