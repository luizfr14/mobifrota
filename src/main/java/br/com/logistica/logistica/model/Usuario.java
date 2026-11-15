package br.com.logistica.logistica.model;

import br.com.logistica.logistica.model.enums.PerfilUsuario;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Usuário da logística (painel). A senha é guardada só como hash bcrypt. */
@Entity
@Table(name = "usuario")
@Getter @Setter @NoArgsConstructor
public class Usuario {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "nome", nullable = false, length = 120) private String nome;
    /** Sempre em minúsculas. */
    @Column(name = "email", nullable = false, unique = true, length = 150) private String email;
    @JsonIgnore @Column(name = "senha_hash", nullable = false, length = 100) private String senhaHash;
    @Enumerated(EnumType.STRING) @Column(name = "perfil", nullable = false, length = 12) private PerfilUsuario perfil = PerfilUsuario.OPERADOR;
    @Column(name = "ativo", nullable = false) private boolean ativo = true;
    @Column(name = "falhas_login", nullable = false) private int falhasLogin;
    @Column(name = "bloqueado_ate") private LocalDateTime bloqueadoAte;
    @Column(name = "criado_em", nullable = false) private LocalDateTime criadoEm;
    @Column(name = "ultimo_acesso_em") private LocalDateTime ultimoAcessoEm;
}
