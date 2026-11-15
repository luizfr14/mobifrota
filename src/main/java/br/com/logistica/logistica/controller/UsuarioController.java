package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.dto.UsuarioDtos.UsuarioRequest;
import br.com.logistica.logistica.controller.dto.UsuarioDtos.UsuarioResponse;
import br.com.logistica.logistica.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Gestão de usuários da logística. Restrito ao perfil ADMIN (ver SecurityConfiguration). */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {
    private final UsuarioService usuarios;

    public UsuarioController(UsuarioService usuarios) { this.usuarios = usuarios; }

    @GetMapping
    public List<UsuarioResponse> listar() {
        return usuarios.listar().stream().map(UsuarioResponse::de).toList();
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> criar(@Valid @RequestBody UsuarioRequest req) {
        return ResponseEntity.status(201).body(UsuarioResponse.de(usuarios.criar(req.nome(), req.email(), req.senha(), req.perfil())));
    }

    @PutMapping("/{id}")
    public UsuarioResponse atualizar(@PathVariable Long id, @Valid @RequestBody UsuarioRequest req) {
        return UsuarioResponse.de(usuarios.atualizar(id, req.nome(), req.email(), req.perfil(), req.ativo() == null || req.ativo(), req.senha()));
    }

    /** Usuários não são apagados (o nome deles aparece no histórico das viagens): "excluir" desativa. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> desativar(@PathVariable Long id) {
        var u = usuarios.listar().stream().filter(x -> x.getId().equals(id)).findFirst().orElse(null);
        if (u == null) return ResponseEntity.notFound().build();
        usuarios.atualizar(id, u.getNome(), u.getEmail(), u.getPerfil(), false, null);
        return ResponseEntity.noContent().build();
    }
}
