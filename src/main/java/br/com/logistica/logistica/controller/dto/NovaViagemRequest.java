package br.com.logistica.logistica.controller.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Criação + planejamento de viagem numa única chamada. */
public record NovaViagemRequest(
        @NotNull(message = "Escolha o caminhão.") Long caminhaoId,
        @NotEmpty(message = "Escolha ao menos uma carga.") List<Long> cargaIds,
        @Size(max = 500, message = "A observação deve ter no máximo 500 caracteres.") String observacao) { }
