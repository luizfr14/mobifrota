package br.com.logistica.logistica;

import br.com.logistica.logistica.model.Motorista;
import br.com.logistica.logistica.model.MotoristaSessao;
import br.com.logistica.logistica.model.Usuario;
import br.com.logistica.logistica.model.UsuarioSessao;
import br.com.logistica.logistica.model.enums.PerfilUsuario;
import br.com.logistica.logistica.repository.MotoristaSessaoRepository;
import br.com.logistica.logistica.repository.UsuarioSessaoRepository;
import br.com.logistica.logistica.security.MotoristaPrincipal;
import br.com.logistica.logistica.security.TmsAuthenticationFilter;
import br.com.logistica.logistica.security.UsuarioPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TmsAuthenticationFilterTests {
    private MotoristaSessaoRepository motoristas;
    private UsuarioSessaoRepository usuarios;
    private TmsAuthenticationFilter filter;

    @BeforeEach
    void setup() {
        motoristas = mock(MotoristaSessaoRepository.class);
        usuarios = mock(UsuarioSessaoRepository.class);
        filter = new TmsAuthenticationFilter(motoristas, usuarios);
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void driverBearerTokenAuthenticatesItsSessionIdentity() throws Exception {
        Motorista m = new Motorista();
        m.setId(25L);
        m.setAtivo(true);
        MotoristaSessao s = new MotoristaSessao();
        s.setId(31L);
        s.setMotorista(m);
        String token = "opaque-driver-token";
        when(motoristas.findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(eq(TmsAuthenticationFilter.sha256(token)), any(LocalDateTime.class))).thenReturn(Optional.of(s));
        var request = new MockHttpServletRequest("GET", "/api/motorista/viagem-atual");
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        var principal = assertInstanceOf(MotoristaPrincipal.class, SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        assertEquals(25L, principal.motoristaId());
        assertEquals(31L, principal.sessaoId());
    }

    @Test
    void userSessionGivesLogisticsRoleAndAdminGetsAdminRole() throws Exception {
        Usuario u = new Usuario();
        u.setId(3L);
        u.setNome("Ana");
        u.setAtivo(true);
        u.setPerfil(PerfilUsuario.ADMIN);
        UsuarioSessao s = new UsuarioSessao();
        s.setId(9L);
        s.setUsuario(u);
        when(usuarios.findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(eq(TmsAuthenticationFilter.sha256("tok")), any(LocalDateTime.class))).thenReturn(Optional.of(s));
        var request = new MockHttpServletRequest("GET", "/api/cargas");
        request.addHeader("Authorization", "Bearer tok");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("Ana", assertInstanceOf(UsuarioPrincipal.class, auth.getPrincipal()).nome());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_LOGISTICA")));
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void oldFixedKeyHeaderNoLongerAuthenticates() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/cargas");
        request.addHeader("X-TMS-Admin-Key", "minha-chave-123");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void inactiveUserSessionIsIgnored() throws Exception {
        Usuario u = new Usuario();
        u.setAtivo(false);
        u.setPerfil(PerfilUsuario.OPERADOR);
        UsuarioSessao s = new UsuarioSessao();
        s.setUsuario(u);
        when(usuarios.findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(any(), any())).thenReturn(Optional.of(s));
        var request = new MockHttpServletRequest("GET", "/api/cargas");
        request.addHeader("Authorization", "Bearer x");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
