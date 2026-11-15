package br.com.logistica.logistica.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "tipo_carga")
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class TipoCarga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Informe o nome do tipo.")
    @Size(max = 60, message = "O nome deve ter no máximo 60 caracteres.")
    @Column(name = "nome", nullable = false, unique = true, length = 60)
    private String nome;

    @Column(name = "descricao", length = 255)
    private String descricao;

    /**
     * true  = cargas deste tipo podem dividir o caminhão com outras cargas;
     * false = cargas deste tipo sempre viajam sozinhas.
     */
    @Column(name = "permite_compartilhamento", nullable = false)
    private boolean permiteCompartilhamento = false;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    /** Tipos de carroceria que podem transportar este tipo de carga. */
    @ManyToMany
    @JoinTable(
            name = "tipo_carga_tipo_carroceria",
            joinColumns = @JoinColumn(name = "tipo_carga_id"),
            inverseJoinColumns = @JoinColumn(name = "tipo_carroceria_id"))
    private Set<TipoCarroceria> carroceriasCompativeis = new HashSet<>();
}
