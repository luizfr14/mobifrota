package br.com.logistica.logistica.controller.dto;
import java.time.LocalDateTime;
public record MotoristaSessaoResponse(String accessToken, String tipo, LocalDateTime expiraEm) { }
