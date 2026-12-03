package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "parada_viagem", uniqueConstraints = @UniqueConstraint(columnNames = {"solicitacao_id", "ordem"}))
@Getter @Setter @NoArgsConstructor
public class ParadaViagem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "solicitacao_id", nullable = false) private Solicitacao solicitacao;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "carga_id") private Carga carga;
    @Column(name = "ordem", nullable = false) private Integer ordem;
    @Enumerated(EnumType.STRING) @Column(name = "tipo", nullable = false, length = 16) private TipoParadaViagem tipo;
    @Column(name = "endereco", nullable = false, length = 500) private String endereco;
    @Column(name = "latitude", nullable = false, precision = 10, scale = 7) private BigDecimal latitude;
    @Column(name = "longitude", nullable = false, precision = 10, scale = 7) private BigDecimal longitude;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 16) private StatusParadaViagem status = StatusParadaViagem.PENDENTE;
    @Column(name = "distancia_trecho_m", precision = 12, scale = 2) private BigDecimal distanciaTrechoMetros;
    @Column(name = "duracao_trecho_s") private Long duracaoTrechoSegundos;
    @Column(name = "polyline_trecho", columnDefinition = "text") private String polylineTrecho;
    @Column(name = "previsao_chegada") private LocalDateTime previsaoChegada;
    /** Restrição de circulação apontada pela HERE no trecho até esta parada (ex.: peso máximo, horário). */
    @Column(name = "alerta_restricao", length = 500) private String alertaRestricao;
    /** Chegada fora do horário de recebimento do cliente: quanto o caminhão espera até a abertura. */
    @Column(name = "aviso_horario", length = 300) private String avisoHorario;
    @Column(name = "chegada_em") private LocalDateTime chegadaEm;
}
