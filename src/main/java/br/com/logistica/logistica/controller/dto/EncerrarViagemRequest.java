package br.com.logistica.logistica.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Encerramento de viagem já despachada. O motivo fica no histórico. */
public record EncerrarViagemRequest(
        @NotBlank(message = "Informe o motivo do encerramento.") @Size(max = 500, message = "O motivo deve ter no máximo 500 caracteres.") String motivo,
        boolean caminhaoEmManutencao) { }
