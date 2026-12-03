package br.com.logistica.logistica;

import br.com.logistica.logistica.model.Usuario;
import br.com.logistica.logistica.model.enums.PerfilUsuario;
import br.com.logistica.logistica.repository.UsuarioRepository;
import br.com.logistica.logistica.repository.UsuarioSessaoRepository;
import br.com.logistica.logistica.service.ConflitoException;
import br.com.logistica.logistica.service.CredenciaisInvalidasException;
import br.com.logistica.logistica.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UsuarioServiceTests {
    private UsuarioRepository usuarios;
    private UsuarioSessaoRepository sessoes;
    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private UsuarioService service;

    @BeforeEach
    void setup() {
        usuarios = mock(UsuarioRepository.class);
        sessoes = mock(UsuarioSessaoRepository.class);
        when(usuarios.save(any())).thenAnswer(i -> i.getArgument(0));
        service = new UsuarioService(usuarios, sessoes, encoder, "chave-de-instalacao-forte", 10);
    }

    @Test
    void firstAdminRequiresInstallationKeyAndSetupClosesAfterwards() {
        when(usuarios.count()).thenReturn(0L);
        assertThrows(CredenciaisInvalidasException.class,
                () -> service.configurarPrimeiroAdmin("errada", "Ana", "ana@x.com", "senha-forte-123"));
        var sessao = service.configurarPrimeiroAdmin("chave-de-instalacao-forte", "Ana", "ANA@X.com", "senha-forte-123");
        assertEquals(PerfilUsuario.ADMIN, sessao.perfil());
        assertEquals("ana@x.com", sessao.email(), "e-mail normalizado");
        assertFalse(sessao.accessToken().isBlank());

        // com um usuário já cadastrado, a instalação fica fechada
        when(usuarios.count()).thenReturn(1L);
        assertThrows(ConflitoException.class,
                () -> service.configurarPrimeiroAdmin("chave-de-instalacao-forte", "Invasor", "x@x.com", "senha-forte-123"));
    }

    @Test
    void fifthWrongPasswordLocksAccountAndSameMessageForUnknownEmail() {
        Usuario u = usuario(PerfilUsuario.OPERADOR, true);
        when(usuarios.findByEmailForUpdate("op@x.com")).thenReturn(Optional.of(u));
        for (int i = 0; i < 5; i++) assertThrows(CredenciaisInvalidasException.class, () -> service.login("op@x.com", "errada-errada"));
        assertNotNull(u.getBloqueadoAte());
        assertTrue(u.getBloqueadoAte().isAfter(LocalDateTime.now()));
        // mesmo com a senha certa, continua bloqueado
        var bloqueado = assertThrows(CredenciaisInvalidasException.class, () -> service.login("op@x.com", "senha-correta-1"));
        assertTrue(bloqueado.getMessage().contains("Aguarde"));
        // e-mail inexistente: mesma mensagem genérica de senha errada
        var inexistente = assertThrows(CredenciaisInvalidasException.class, () -> service.login("ninguem@x.com", "qualquer-coisa"));
        assertEquals("E-mail ou senha inválidos.", inexistente.getMessage());
    }

    @Test
    void correctPasswordCreatesSession() {
        Usuario u = usuario(PerfilUsuario.OPERADOR, true);
        when(usuarios.findByEmailForUpdate("op@x.com")).thenReturn(Optional.of(u));
        var sessao = service.login("op@x.com", "senha-correta-1");
        assertEquals("Operador", sessao.nome());
        verify(sessoes).save(any());
    }

    @Test
    void lastActiveAdminCannotBeDeactivatedOrDemoted() {
        Usuario admin = usuario(PerfilUsuario.ADMIN, true);
        admin.setId(1L);
        when(usuarios.findById(1L)).thenReturn(Optional.of(admin));
        when(usuarios.countByPerfilAndAtivoTrue(PerfilUsuario.ADMIN)).thenReturn(1L);
        assertThrows(ConflitoException.class, () -> service.atualizar(1L, "Admin", "op@x.com", PerfilUsuario.OPERADOR, true, null));
        assertThrows(ConflitoException.class, () -> service.atualizar(1L, "Admin", "op@x.com", PerfilUsuario.ADMIN, false, null));
    }

    private Usuario usuario(PerfilUsuario perfil, boolean ativo) {
        Usuario u = new Usuario();
        u.setId(5L);
        u.setNome("Operador");
        u.setEmail("op@x.com");
        u.setPerfil(perfil);
        u.setAtivo(ativo);
        u.setSenhaHash(encoder.encode("senha-correta-1"));
        u.setCriadoEm(LocalDateTime.now());
        return u;
    }
}
