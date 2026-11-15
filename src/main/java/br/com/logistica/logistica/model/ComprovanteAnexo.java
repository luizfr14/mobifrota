package br.com.logistica.logistica.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

/** Imagem anexada a um comprovante de entrega (assinatura do recebedor ou foto da mercadoria/canhoto). */
@Entity
@Table(name = "comprovante_anexo", uniqueConstraints = @UniqueConstraint(columnNames = {"comprovante_id", "tipo"}))
@Getter @Setter @NoArgsConstructor
public class ComprovanteAnexo {
    public enum Tipo { ASSINATURA, FOTO }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "comprovante_id", nullable = false) private ComprovanteEntrega comprovante;
    @Enumerated(EnumType.STRING) @Column(name = "tipo", nullable = false, length = 12) private Tipo tipo;
    @Column(name = "content_type", nullable = false, length = 20) private String contentType;
    /** Bytes da imagem (bytea no PostgreSQL). */
    @Column(name = "dados", nullable = false) private byte[] dados;
    @Column(name = "criado_em", nullable = false) private LocalDateTime criadoEm;
}
