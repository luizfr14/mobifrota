package br.com.logistica.logistica.model;

import br.com.logistica.logistica.model.enums.StatusCaminhao;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "caminhao")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Caminhao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 7 caracteres, sem hífen, maiúsculas (padrão antigo ou Mercosul). */
    @NotBlank(message = "Informe a placa.")
    @Pattern(regexp = "[A-Z]{3}[0-9][A-Z0-9][0-9]{2}", message = "Placa inválida. Use o formato ABC1234 ou ABC1D23.")
    @Column(name = "placa", nullable = false, unique = true, length = 7)
    private String placa;

    @Size(max = 60, message = "A marca deve ter no máximo 60 caracteres.")
    @Column(name = "marca", length = 60)
    private String marca;

    @NotBlank(message = "Informe o modelo do caminhão.")
    @Size(max = 80, message = "O modelo deve ter no máximo 80 caracteres.")
    @Column(name = "modelo", nullable = false, length = 80)
    private String modelo;

    @Min(value = 1950, message = "Ano de fabricação inválido.")
    @Max(value = 2100, message = "Ano de fabricação inválido.")
    @Column(name = "ano_fabricacao")
    private Integer anoFabricacao;

    @NotNull(message = "Selecione a carroceria instalada no caminhão.")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "carroceria_id", nullable = false, unique = true)
    private Carroceria carroceria;

    /** Tara do veículo (chassi/cavalo, sem a carroceria), em KG. Entra na conta do PBT. */
    @NotNull(message = "Informe a tara do caminhão (peso do veículo vazio, sem carroceria).")
    @PositiveOrZero(message = "A tara do caminhão não pode ser negativa.")
    @Column(name = "tara_kg", precision = 12, scale = 3)
    private BigDecimal taraKg;

    /** Consumo médio (km/l), usado só na estimativa de CO₂. Opcional. */
    @Positive(message = "O consumo médio deve ser maior que zero.")
    @Max(value = 30, message = "Consumo médio fora da faixa esperada para caminhão.")
    @Column(name = "consumo_km_l", precision = 5, scale = 2)
    private BigDecimal consumoKmPorLitro;

    /** Altura total do veículo carregado, do chão ao ponto mais alto (m). Usada na rota para evitar viadutos/túneis baixos. */
    @Positive(message = "A altura total deve ser maior que zero.")
    @DecimalMax(value = "5.0", message = "Altura total acima de 5 m: confira o valor (o limite legal comum é 4,40 m).")
    @Column(name = "altura_total_m", precision = 4, scale = 2)
    private BigDecimal alturaTotalM;

    /** Largura total do veículo (m). */
    @Positive(message = "A largura total deve ser maior que zero.")
    @DecimalMax(value = "3.2", message = "Largura total acima de 3,2 m: confira o valor (o limite legal comum é 2,60 m).")
    @Column(name = "largura_total_m", precision = 4, scale = 2)
    private BigDecimal larguraTotalM;

    /** Comprimento total do veículo ou da combinação (m). */
    @Positive(message = "O comprimento total deve ser maior que zero.")
    @DecimalMax(value = "30.0", message = "Comprimento total acima de 30 m: confira o valor.")
    @Column(name = "comprimento_total_m", precision = 5, scale = 2)
    private BigDecimal comprimentoTotalM;

    /** Peso bruto total (PBT) do caminhão, em KG: tara + carroceria + carga não podem passar disso. */
    @NotNull(message = "Informe a capacidade total do caminhão.")
    @Positive(message = "A capacidade total do caminhão deve ser maior que zero.")
    @Column(name = "capacidade_peso_kg", nullable = false, precision = 12, scale = 3)
    private BigDecimal capacidadePesoKg;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StatusCaminhao status = StatusCaminhao.DISPONIVEL;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;
}
