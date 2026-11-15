package br.com.logistica.logistica.model.enums;

public enum StatusSolicitacao {
    PENDENTE,     // criada, ainda sem caminhão
    ALOCADA,      // rota calculada, caminhão reservado (motorista pode estar escalado)
    EM_TRANSITO,  // despachada
    CONCLUIDA,    // todas as entregas feitas e retorno ao CD confirmado
    CANCELADA,    // desfeita antes de sair do CD
    ENCERRADA     // interrompida depois do despacho (quebra, acidente, erro de despacho), com motivo registrado
}
