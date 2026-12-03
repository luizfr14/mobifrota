package br.com.logistica.logistica.controller.dto;

import br.com.logistica.logistica.model.enums.StatusCarga;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

public record ViagemMotoristaResponse(Long viagemId, String status, List<ParadaMotorista> paradas, Long proximaParadaId, PosicaoAtual ultimaPosicao) {
    /** capturadaEm vai com offset UTC explícito (antes era lida pelo navegador como horário local). */
    public record PosicaoAtual(BigDecimal latitude, BigDecimal longitude, OffsetDateTime capturadaEm) { }

    public record ParadaMotorista(Long paradaId, Integer ordem, String tipo, Long cargaId, String descricaoCarga, String cliente,
                                  String endereco, BigDecimal latitude, BigDecimal longitude, String status,
                                  LocalDateTime previsaoChegada, StatusCarga statusCarga, String polylineTrecho,
                                  String alertaRestricao, String avisoHorario) { }
}
