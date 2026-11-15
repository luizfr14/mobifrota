package br.com.logistica.logistica.controller.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
public record PosicaoMotoristaRequest(@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
 @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
 @NotNull @DecimalMin("0.0") BigDecimal precisaoMetros, @NotNull OffsetDateTime capturadaEm) { }
