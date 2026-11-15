package br.com.logistica.logistica.model;

import br.com.logistica.logistica.model.enums.StatusSolicitacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Solicitação de transporte (uma viagem). Agrupa as cargas que vão juntas
 * no mesmo caminhão. Nasce PENDENTE, sem caminhão/motorista.
 */
@Entity
@Table(name = "solicitacao")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Getter
@Setter
@NoArgsConstructor
public class Solicitacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null enquanto a solicitação não foi alocada. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caminhao_id")
    private Caminhao caminhao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "motorista_id")
    private Motorista motorista;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StatusSolicitacao status = StatusSolicitacao.PENDENTE;

    @CreationTimestamp
    @Column(name = "data_solicitacao", nullable = false, updatable = false)
    private LocalDateTime dataSolicitacao;

    @Column(name = "data_prevista")
    private LocalDate dataPrevista;

    /** Preenchido pelo cálculo de rota. */
    @Column(name = "distancia_km", precision = 10, scale = 2)
    private BigDecimal distanciaKm;

    /** Preenchido pelo cálculo de rota. */
    @Column(name = "custo_estimado", precision = 12, scale = 2)
    private BigDecimal custoEstimado;

    /** Momento real da saída do CD (base da previsão de chegada e dos indicadores). */
    @Column(name = "despachada_em")
    private LocalDateTime despachadaEm;

    /** Momento em que o retorno ao CD foi confirmado. */
    @Column(name = "concluida_em")
    private LocalDateTime concluidaEm;

    @Column(name = "observacao", length = 500)
    private String observacao;

    /** Lado inverso; quem grava o vínculo é Carga.solicitacao. */
    @OneToMany(mappedBy = "solicitacao")
    private List<Carga> cargas = new ArrayList<>();
}
