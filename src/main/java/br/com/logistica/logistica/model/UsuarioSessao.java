package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Sessão do painel da logística. O token é aleatório e fica guardado só como hash SHA-256. */
@Entity
@Table(name = "usuario_sessao", indexes = @Index(name = "idx_usuario_sessao_token", columnList = "token_hash", unique = true))
@Getter @Setter @NoArgsConstructor
public class UsuarioSessao {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "usuario_id", nullable = false) private Usuario usuario;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(name = "criada_em", nullable = false) private LocalDateTime criadaEm;
    @Column(name = "expira_em", nullable = false) private LocalDateTime expiraEm;
    @Column(name = "revogada_em") private LocalDateTime revogadaEm;
}
