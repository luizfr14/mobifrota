package br.com.logistica.logistica.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Endereço reutilizado por Fornecedor (origem), Cliente (destino) e Carga (entrega alternativa).
 * As colunas ficam na própria tabela da entidade que o embute.
 * Latitude/longitude não são digitadas: a rota geocodifica o endereço pelo HERE.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Endereco {

    @NotBlank(message = "Informe o logradouro (rua/avenida).")
    @Size(max = 150, message = "O logradouro deve ter no máximo 150 caracteres.")
    @Column(name = "logradouro", nullable = false, length = 150)
    private String logradouro;

    @Size(max = 10, message = "O número deve ter no máximo 10 caracteres.")
    @Column(name = "numero", length = 10)
    private String numero;

    @Size(max = 100, message = "O complemento deve ter no máximo 100 caracteres.")
    @Column(name = "complemento", length = 100)
    private String complemento;

    @Size(max = 80, message = "O bairro deve ter no máximo 80 caracteres.")
    @Column(name = "bairro", length = 80)
    private String bairro;

    @NotBlank(message = "Informe a cidade.")
    @Size(max = 80, message = "A cidade deve ter no máximo 80 caracteres.")
    @Column(name = "cidade", nullable = false, length = 80)
    private String cidade;

    @NotBlank(message = "Informe a UF.")
    @Pattern(regexp = "[A-Z]{2}", message = "UF inválida. Use a sigla com 2 letras, por exemplo SP.")
    @Column(name = "uf", nullable = false, length = 2)
    private String uf;

    /** Somente dígitos. */
    @Pattern(regexp = "\\d{8}", message = "CEP inválido. Informe os 8 números.")
    @Column(name = "cep", length = 8)
    private String cep;

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;
}
