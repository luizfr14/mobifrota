package br.com.logistica.logistica.controller.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PosicaoViagemResponse(Long id, Long motoristaId, BigDecimal latitude, BigDecimal longitude, BigDecimal precisaoMetros,
                                    OffsetDateTime capturadaEm, OffsetDateTime recebidaEm) { }
