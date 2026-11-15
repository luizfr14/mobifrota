package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Comprovante de entrega (POD). Registra quem recebeu, onde o motorista estava e quando.
 * Assinatura e foto ficam em {@link ComprovanteAnexo} para não serem carregadas em listagens.
 */
@Entity
@Table(name = "comprovante_entrega")
@Getter @Setter @NoArgsConstructor
public class ComprovanteEntrega {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "carga_id", nullable = false, unique = true) private Carga carga;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "solicitacao_id", nullable = false) private Solicitacao solicitacao;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "motorista_id", nullable = false) private Motorista motorista;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "posicao_id", nullable = false) private RastreamentoPosicao posicao;
    @Column(name = "entregue_em", nullable = false) private LocalDateTime entregueEm;
    @Column(name = "observacao", length = 500) private String observacao;
    /** Nome de quem recebeu a mercadoria. */
    @Column(name = "nome_recebedor", length = 100) private String nomeRecebedor;
    /** Documento do recebedor (opcional, só dígitos). Exibido sempre mascarado. */
    @Column(name = "documento_recebedor", length = 20) private String documentoRecebedor;
    /** Distância (m) entre a última posição GPS e o ponto de entrega no momento da confirmação. */
    @Column(name = "distancia_m", precision = 9, scale = 1) private BigDecimal distanciaMetros;
}
