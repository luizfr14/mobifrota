package br.com.logistica.logistica.controller.dto;
import jakarta.validation.constraints.NotNull;
public record MotoristaViagemRequest(@NotNull Long motoristaId) { }
