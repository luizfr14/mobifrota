package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.dto.UsuarioDtos.LoginRequest;
import br.com.logistica.logistica.controller.dto.UsuarioDtos.SetupRequest;
import br.com.logistica.logistica.security.UsuarioPrincipal;
import br.com.logistica.logistica.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Login da logística. status/setup/login são públicos; me/logout exigem sessão. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UsuarioService usuarios;

    public AuthController(UsuarioService usuarios) { this.usuarios = usuarios; }

    /** Diz à tela de login se ainda é preciso criar o primeiro administrador. */
    @GetMapping("/status")
    public Map<String, Boolean> status() {
        return Map.of("setupNecessario", usuarios.setupNecessario());
    }

    @PostMapping("/setup")
    public UsuarioService.Sessao setup(@Valid @RequestBody SetupRequest req) {
        return usuarios.configurarPrimeiroAdmin(req.chaveInstalacao(), req.nome(), req.email(), req.senha());
    }

    @PostMapping("/login")
    public UsuarioService.Sessao login(@Valid @RequestBody LoginRequest req) {
        return usuarios.login(req.email(), req.senha());
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return Map.of("id", principal.usuarioId(), "nome", principal.nome(), "perfil", principal.perfil());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UsuarioPrincipal principal) {
        usuarios.logout(principal.sessaoId());
        return ResponseEntity.noContent().build();
    }
}
