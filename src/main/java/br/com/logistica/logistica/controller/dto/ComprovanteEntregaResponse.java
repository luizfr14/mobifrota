package br.com.logistica.logistica.controller.dto;

import br.com.logistica.logistica.model.ComprovanteAnexo;
import br.com.logistica.logistica.model.ComprovanteEntrega;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

public record ComprovanteEntregaResponse(Long id, Long cargaId, String cargaDescricao, Long viagemId, Long motoristaId,
                                         LocalDateTime entregueEm, String observacao, String nomeRecebedor,
                                         String documentoRecebedorMascarado, BigDecimal distanciaMetros,
                                         boolean temAssinatura, boolean temFoto) {

    public static ComprovanteEntregaResponse de(ComprovanteEntrega c, Set<ComprovanteAnexo.Tipo> anexos) {
        return new ComprovanteEntregaResponse(c.getId(), c.getCarga().getId(), c.getCarga().getDescricao(), c.getSolicitacao().getId(),
                c.getMotorista().getId(), c.getEntregueEm(), c.getObservacao(), c.getNomeRecebedor(),
                mascarar(c.getDocumentoRecebedor()), c.getDistanciaMetros(),
                anexos.contains(ComprovanteAnexo.Tipo.ASSINATURA), anexos.contains(ComprovanteAnexo.Tipo.FOTO));
    }

    /** LGPD (minimização): CPF no padrão ***.456.789-**; outros documentos mostram só os 3 últimos dígitos. */
    public static String mascarar(String doc) {
        if (doc == null || doc.isBlank()) return null;
        if (doc.length() == 11) return "***." + doc.substring(3, 6) + "." + doc.substring(6, 9) + "-**";
        return "*".repeat(Math.max(0, doc.length() - 3)) + doc.substring(Math.max(0, doc.length() - 3));
    }
}
