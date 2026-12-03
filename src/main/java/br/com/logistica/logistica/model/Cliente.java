package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

/** Destino da carga (local de entrega). */
@Entity
@Table(name = "cliente")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe o nome ou razão social do cliente.")
    @Size(max = 150, message = "O nome deve ter no máximo 150 caracteres.")
    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    /** CPF (11) ou CNPJ (14), somente dígitos. */
    @NotBlank(message = "Informe o CPF ou CNPJ do cliente.")
    @Pattern(regexp = "\\d{11}|\\d{14}", message = "Documento inválido. Informe um CPF (11 números) ou CNPJ (14 números).")
    @Column(name = "documento", nullable = false, unique = true, length = 14)
    private String documento;

    @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres.")
    @Column(name = "telefone", length = 20)
    private String telefone;

    @Email(message = "E-mail do cliente inválido.")
    @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres.")
    @Column(name = "email", length = 150)
    private String email;

    @NotNull(message = "Informe o endereço do cliente.")
    @Valid
    @Embedded
    private Endereco endereco;

    /**
     * Janela em que o cliente recebe mercadoria (vale para todos os dias). As duas vazias = recebe a qualquer hora.
     * Usada na previsão de chegada: fora da janela, o caminhão espera a abertura.
     */
    @Column(name = "horario_abertura")
    private LocalTime horarioAbertura;

    @Column(name = "horario_fechamento")
    private LocalTime horarioFechamento;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;
}
