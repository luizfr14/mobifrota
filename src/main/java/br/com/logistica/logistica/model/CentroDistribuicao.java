package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Centro de distribuição: de onde os caminhões saem e para onde voltam.
 * É um dado da empresa (igual para todos os usuários), cadastrado pelo administrador.
 * Hoje o sistema usa um único CD; a tabela já comporta vários (filiais) no futuro.
 */
@Entity
@Table(name = "centro_distribuicao")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class CentroDistribuicao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe o nome do centro de distribuição.")
    @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres.")
    @Column(name = "nome", nullable = false, length = 100)
    private String nome;

    @NotNull(message = "Informe o endereço do centro de distribuição.")
    @Valid
    @Embedded
    private Endereco endereco;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Size(max = 150)
    @Column(name = "atualizado_por", length = 150)
    private String atualizadoPor;
}
