package br.com.logistica.logistica.model;

import br.com.logistica.logistica.model.enums.StatusCarga;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "carga")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Carga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe a descrição da carga.")
    @Size(max = 200, message = "A descrição deve ter no máximo 200 caracteres.")
    @Column(name = "descricao", nullable = false, length = 200)
    private String descricao;

    @NotNull(message = "Selecione o tipo de carga.")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_carga_id", nullable = false)
    private TipoCarga tipoCarga;

    @NotNull(message = "Selecione o fornecedor (local de coleta).")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id", nullable = false)
    private Fornecedor fornecedor;

    @NotNull(message = "Selecione o cliente (destinatário).")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    /** Opcional: quando preenchido, substitui o endereço do cliente nesta entrega. */
    @Valid
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "logradouro", column = @Column(name = "entrega_logradouro", length = 150)),
            @AttributeOverride(name = "numero", column = @Column(name = "entrega_numero", length = 10)),
            @AttributeOverride(name = "complemento", column = @Column(name = "entrega_complemento", length = 100)),
            @AttributeOverride(name = "bairro", column = @Column(name = "entrega_bairro", length = 80)),
            @AttributeOverride(name = "cidade", column = @Column(name = "entrega_cidade", length = 80)),
            @AttributeOverride(name = "uf", column = @Column(name = "entrega_uf", length = 2)),
            @AttributeOverride(name = "cep", column = @Column(name = "entrega_cep", length = 8)),
            @AttributeOverride(name = "latitude", column = @Column(name = "entrega_latitude", precision = 9, scale = 6)),
            @AttributeOverride(name = "longitude", column = @Column(name = "entrega_longitude", precision = 9, scale = 6))
    })
    private Endereco enderecoEntrega;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitacao_id")
    @JsonIgnore
    private Solicitacao solicitacao;

    @NotNull(message = "Informe a quantidade de volumes.")
    @Positive(message = "A quantidade de volumes deve ser maior que zero.")
    @Column(name = "quantidade_caixas", nullable = false)
    private Integer quantidadeCaixas;

    @NotNull(message = "Informe o comprimento do volume.")
    @Positive(message = "O comprimento do volume deve ser maior que zero.")
    @Column(name = "comprimento_caixa_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal comprimentoCaixa;

    @NotNull(message = "Informe a largura do volume.")
    @Positive(message = "A largura do volume deve ser maior que zero.")
    @Column(name = "largura_caixa_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal larguraCaixa;

    @NotNull(message = "Informe a altura do volume.")
    @Positive(message = "A altura do volume deve ser maior que zero.")
    @Column(name = "altura_caixa_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal alturaCaixa;

    @NotNull(message = "Informe o peso por volume.")
    @Positive(message = "O peso por volume deve ser maior que zero.")
    @Column(name = "peso_caixa_kg", nullable = false, precision = 12, scale = 3)
    private BigDecimal pesoCaixaKg;

    @Column(name = "prazo_entrega")
    private LocalDate prazoEntrega;

    /** Código aleatório (não sequencial) do link público de rastreio. */
    @Column(name = "codigo_rastreio", length = 32, unique = true)
    private String codigoRastreio;

    @Column(name = "ordem_entrega")
    private Integer ordemEntrega;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StatusCarga status = StatusCarga.PENDENTE;

    @Transient
    public BigDecimal getPesoTotalKg() {
        return pesoCaixaKg == null || quantidadeCaixas == null ? BigDecimal.ZERO : pesoCaixaKg.multiply(BigDecimal.valueOf(quantidadeCaixas));
    }

    @Transient
    public BigDecimal getVolumeTotalM3() {
        if (comprimentoCaixa == null || larguraCaixa == null || alturaCaixa == null || quantidadeCaixas == null) return BigDecimal.ZERO;
        return comprimentoCaixa.multiply(larguraCaixa).multiply(alturaCaixa).multiply(BigDecimal.valueOf(quantidadeCaixas));
    }
}
