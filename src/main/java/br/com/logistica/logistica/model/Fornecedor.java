package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Origem da carga (local de coleta). */
@Entity
@Table(name = "fornecedor")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Fornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe a razão social do fornecedor.")
    @Size(max = 150, message = "A razão social deve ter no máximo 150 caracteres.")
    @Column(name = "razao_social", nullable = false, length = 150)
    private String razaoSocial;

    @Size(max = 150, message = "O nome fantasia deve ter no máximo 150 caracteres.")
    @Column(name = "nome_fantasia", length = 150)
    private String nomeFantasia;

    /** Somente dígitos (14). */
    @NotBlank(message = "Informe o CNPJ do fornecedor.")
    @Pattern(regexp = "\\d{14}", message = "CNPJ inválido. Informe os 14 números.")
    @Column(name = "cnpj", nullable = false, unique = true, length = 14)
    private String cnpj;

    @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres.")
    @Column(name = "telefone", length = 20)
    private String telefone;

    @Email(message = "E-mail do fornecedor inválido.")
    @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres.")
    @Column(name = "email", length = 150)
    private String email;

    @NotNull(message = "Informe o endereço do fornecedor.")
    @Valid
    @Embedded
    private Endereco endereco;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;
}
