package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "motorista_acesso")
@Getter @Setter @NoArgsConstructor
public class MotoristaAcesso {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "motorista_id", nullable = false, unique = true) private Motorista motorista;
    @Column(name = "usuario", nullable = false, unique = true, length = 80) private String usuario;
    @JsonIgnore @Column(name = "senha_hash", nullable = false, length = 100) private String senhaHash;
    @Column(name = "falhas_login", nullable = false) private int falhasLogin;
    @Column(name = "bloqueado_ate") private LocalDateTime bloqueadoAte;
    @Column(name = "ativo", nullable = false) private boolean ativo = true;
}
