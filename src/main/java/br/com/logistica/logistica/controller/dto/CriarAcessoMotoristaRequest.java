package br.com.logistica.logistica.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CriarAcessoMotoristaRequest(
        @NotBlank(message = "Informe o usuário.")
        @Size(max = 80, message = "O usuário deve ter no máximo 80 caracteres.")
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "O usuário pode conter apenas letras, números, ponto, hífen e sublinhado (sem espaços).")
        String usuario,
        @NotBlank(message = "Informe a senha.")
        @Size(min = 10, max = 72, message = "A senha deve ter entre 10 e 72 caracteres.")
        String senha) { }
