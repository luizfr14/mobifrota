package br.com.logistica.logistica.controller.dto;
import jakarta.validation.constraints.NotBlank;
public record LoginMotoristaRequest(@NotBlank String usuario, @NotBlank String senha) { }
