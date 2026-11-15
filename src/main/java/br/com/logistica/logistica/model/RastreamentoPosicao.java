package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "rastreamento_posicao", indexes = @Index(name = "idx_rastreamento_viagem_recebida", columnList = "solicitacao_id, recebida_em"))
@Getter @Setter @NoArgsConstructor
public class RastreamentoPosicao {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "solicitacao_id", nullable = false) private Solicitacao solicitacao;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "motorista_id", nullable = false) private Motorista motorista;
    @Column(name = "latitude", nullable = false, precision = 10, scale = 7) private BigDecimal latitude;
    @Column(name = "longitude", nullable = false, precision = 10, scale = 7) private BigDecimal longitude;
    @Column(name = "precisao_m", nullable = false, precision = 7, scale = 2) private BigDecimal precisaoMetros;
    @Column(name = "capturada_em", nullable = false) private LocalDateTime capturadaEm;
    @Column(name = "recebida_em", nullable = false) private LocalDateTime recebidaEm;
}
