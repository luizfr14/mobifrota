package br.com.logistica.logistica.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Confirmação de entrega pelo motorista.
 * assinatura e foto chegam como data URL ("data:image/png;base64,..."). A foto é da mercadoria ou do
 * canhoto assinado, não do recebedor (minimização de dados pessoais).
 */
public record ConfirmarEntregaRequest(
        @Size(max = 500, message = "A observação deve ter no máximo 500 caracteres.") String observacao,
        @NotBlank(message = "Informe o nome de quem recebeu.") @Size(max = 100, message = "O nome do recebedor deve ter no máximo 100 caracteres.") String nomeRecebedor,
        @Pattern(regexp = "\\d{0,14}", message = "Documento do recebedor: informe só números (até 14).") String documentoRecebedor,
        @NotBlank(message = "Colete a assinatura do recebedor.") String assinatura,
        String foto) { }
