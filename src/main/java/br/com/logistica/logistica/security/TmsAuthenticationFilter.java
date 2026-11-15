package br.com.logistica.logistica.security;

import br.com.logistica.logistica.model.enums.PerfilUsuario;
import br.com.logistica.logistica.repository.MotoristaSessaoRepository;
import br.com.logistica.logistica.repository.UsuarioSessaoRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Autenticação por token Bearer (opaco, guardado no banco só como hash SHA-256):
 * <ul>
 *   <li>/api/motorista/** → sessão de motorista (ROLE_MOTORISTA);</li>
 *   <li>demais /api/** → sessão de usuário da logística (ROLE_LOGISTICA; ADMIN recebe também ROLE_ADMIN).</li>
 * </ul>
 * A antiga chave única no cabeçalho X-TMS-Admin-Key foi removida: não identificava quem fez cada ação.
 */
public class TmsAuthenticationFilter extends OncePerRequestFilter {
    private final MotoristaSessaoRepository sessoesMotorista;
    private final UsuarioSessaoRepository sessoesUsuario;

    public TmsAuthenticationFilter(MotoristaSessaoRepository sessoesMotorista, UsuarioSessaoRepository sessoesUsuario) {
        this.sessoesMotorista = sessoesMotorista;
        this.sessoesUsuario = sessoesUsuario;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String path = req.getRequestURI();
        String header = req.getHeader("Authorization");
        if (path.startsWith("/api/") && header != null && header.startsWith("Bearer ")) {
            String hash = sha256(header.substring(7));
            LocalDateTime agora = LocalDateTime.now();
            if (path.startsWith("/api/motorista/")) {
                sessoesMotorista.findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(hash, agora).filter(s -> s.getMotorista().isAtivo()).ifPresent(s ->
                        autenticar(new MotoristaPrincipal(s.getMotorista().getId(), s.getId()), List.of("ROLE_MOTORISTA")));
            } else {
                sessoesUsuario.findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(hash, agora).filter(s -> s.getUsuario().isAtivo()).ifPresent(s -> {
                    var u = s.getUsuario();
                    List<String> papeis = new ArrayList<>(List.of("ROLE_LOGISTICA"));
                    if (u.getPerfil() == PerfilUsuario.ADMIN) papeis.add("ROLE_ADMIN");
                    autenticar(new UsuarioPrincipal(u.getId(), s.getId(), u.getNome(), u.getPerfil()), papeis);
                });
            }
        }
        chain.doFilter(req, res);
    }

    private static void autenticar(Object principal, List<String> papeis) {
        var auth = new UsernamePasswordAuthenticationToken(principal, null, papeis.stream().map(SimpleGrantedAuthority::new).toList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    public static String sha256(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
