package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "motorista_sessao", indexes = @Index(name = "idx_motorista_sessao_token", columnList = "token_hash", unique = true))
@Getter @Setter @NoArgsConstructor
public class MotoristaSessao {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "motorista_id", nullable = false) private Motorista motorista;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(name = "criada_em", nullable = false) private LocalDateTime criadaEm;
    @Column(name = "expira_em", nullable = false) private LocalDateTime expiraEm;
    @Column(name = "revogada_em") private LocalDateTime revogadaEm;
}
