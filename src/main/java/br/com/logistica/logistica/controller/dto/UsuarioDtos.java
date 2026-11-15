package br.com.logistica.logistica.controller.dto;

import br.com.logistica.logistica.model.Usuario;
import br.com.logistica.logistica.model.enums.PerfilUsuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Requisições e respostas de login e gestão de usuários da logística. */
public final class UsuarioDtos {
    private UsuarioDtos() { }

    public record LoginRequest(
            @NotBlank(message = "Informe o e-mail.") String email,
            @NotBlank(message = "Informe a senha.") String senha) { }

    public record SetupRequest(
            @NotBlank(message = "Informe a chave de instalação.") String chaveInstalacao,
            @NotBlank(message = "Informe seu nome.") @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres.") String nome,
            @NotBlank(message = "Informe o e-mail.") @Email(message = "E-mail inválido.") @Size(max = 150) String email,
            @NotBlank(message = "Defina uma senha.") @Size(min = 10, max = 72, message = "A senha deve ter entre 10 e 72 caracteres.") String senha) { }

    /** senha: obrigatória ao criar; ao editar, preencher só para redefinir. */
    public record UsuarioRequest(
            @NotBlank(message = "Informe o nome.") @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres.") String nome,
            @NotBlank(message = "Informe o e-mail.") @Email(message = "E-mail inválido.") @Size(max = 150) String email,
            @NotNull(message = "Escolha o perfil.") PerfilUsuario perfil,
            Boolean ativo,
            @Size(max = 72, message = "A senha deve ter no máximo 72 caracteres.") String senha) { }

    /** Nunca expõe o hash da senha. */
    public record UsuarioResponse(Long id, String nome, String email, PerfilUsuario perfil, boolean ativo,
                                  LocalDateTime bloqueadoAte, LocalDateTime criadoEm, LocalDateTime ultimoAcessoEm) {
        public static UsuarioResponse de(Usuario u) {
            LocalDateTime bloqueio = u.getBloqueadoAte() != null && u.getBloqueadoAte().isAfter(LocalDateTime.now()) ? u.getBloqueadoAte() : null;
            return new UsuarioResponse(u.getId(), u.getNome(), u.getEmail(), u.getPerfil(), u.isAtivo(), bloqueio, u.getCriadoEm(), u.getUltimoAcessoEm());
        }
    }
}
