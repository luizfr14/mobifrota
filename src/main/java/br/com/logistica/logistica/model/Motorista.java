package br.com.logistica.logistica.model;

import br.com.logistica.logistica.model.enums.CategoriaCnh;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "motorista")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Motorista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe o nome do motorista.")
    @Size(max = 150, message = "O nome deve ter no máximo 150 caracteres.")
    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    @NotBlank(message = "Informe o CPF do motorista.")
    @Pattern(regexp = "\\d{11}", message = "CPF inválido. Informe os 11 números.")
    @Column(name = "cpf", nullable = false, unique = true, length = 11)
    private String cpf;

    @NotBlank(message = "Informe o número da CNH.")
    @Pattern(regexp = "\\d{11}", message = "Número da CNH inválido. Informe os 11 números.")
    @Column(name = "cnh_numero", nullable = false, unique = true, length = 11)
    private String cnhNumero;

    @NotNull(message = "Selecione a categoria da CNH.")
    @Enumerated(EnumType.STRING)
    @Column(name = "cnh_categoria", nullable = false, length = 2)
    private CategoriaCnh cnhCategoria;

    @NotNull(message = "Informe a validade da CNH.")
    @Column(name = "cnh_validade", nullable = false)
    private LocalDate cnhValidade;

    @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres.")
    @Column(name = "telefone", length = 20)
    private String telefone;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    /** Controlado pelo fluxo da viagem (false enquanto escalado). */
    @Column(name = "disponivel", nullable = false)
    private boolean disponivel = true;
}
