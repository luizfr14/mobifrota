package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "carroceria")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Carroceria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Informe a capacidade útil da carroceria.")
    @Positive(message = "A capacidade útil da carroceria deve ser maior que zero.")
    @Column(name = "capacidade_peso_kg", nullable = false, precision = 12, scale = 3)
    private BigDecimal capacidadePesoKg;

    @NotNull(message = "Informe o peso próprio da carroceria.")
    @PositiveOrZero(message = "O peso próprio da carroceria não pode ser negativo.")
    @Column(name = "peso_proprio_kg", precision = 12, scale = 3)
    private BigDecimal pesoProprioKg;

    @NotNull(message = "Selecione o tipo de carroceria.")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_carroceria_id", nullable = false)
    private TipoCarroceria tipoCarroceria;

    @NotNull(message = "Informe o comprimento da carroceria.")
    @Positive(message = "O comprimento da carroceria deve ser maior que zero.")
    @Column(name = "comprimento_carroceria_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal comprimentoCarroceria;

    @NotNull(message = "Informe a largura da carroceria.")
    @Positive(message = "A largura da carroceria deve ser maior que zero.")
    @Column(name = "largura_carroceria_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal larguraCarroceria;

    @NotNull(message = "Informe a altura da carroceria.")
    @Positive(message = "A altura da carroceria deve ser maior que zero.")
    @Column(name = "altura_carroceria_m", nullable = false, precision = 8, scale = 3)
    private BigDecimal alturaCarroceria;

    @OneToOne(mappedBy = "carroceria")
    @JsonIgnore
    private Caminhao caminhao;
}
