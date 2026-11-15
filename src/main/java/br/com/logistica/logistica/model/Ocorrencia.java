package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Linha do histórico da viagem: o que aconteceu, quando e quem fez. */
@Entity
@Table(name = "ocorrencia")
@Getter @Setter @NoArgsConstructor
public class Ocorrencia {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @JsonIgnore @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "solicitacao_id", nullable = false) private Solicitacao solicitacao;
    @JsonIgnore @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "carga_id") private Carga carga;
    @Column(name = "descricao", nullable = false, length = 1000) private String descricao;
    /** Usuário da logística ou motorista que gerou o registro ("Sistema" para ações automáticas). */
    @Column(name = "autor", length = 140) private String autor;
    @CreationTimestamp @Column(name = "registrada_em", nullable = false, updatable = false) private LocalDateTime registradaEm;

    public Long getCargaId() { return carga == null ? null : carga.getId(); }
}
