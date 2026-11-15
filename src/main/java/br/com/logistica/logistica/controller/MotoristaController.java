package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.controller.dto.CriarAcessoMotoristaRequest;
import br.com.logistica.logistica.controller.dto.LoginMotoristaRequest;
import br.com.logistica.logistica.controller.dto.MotoristaSessaoResponse;
import br.com.logistica.logistica.model.Motorista;
import br.com.logistica.logistica.repository.MotoristaRepository;
import br.com.logistica.logistica.service.ConflitoException;
import br.com.logistica.logistica.service.MotoristaAcessoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/motoristas")
public class MotoristaController extends CrudController<Motorista> {
    private final MotoristaAcessoService acessos;

    public MotoristaController(MotoristaRepository r, MotoristaAcessoService acessos) {
        super(r, Motorista::setId);
        this.acessos = acessos;
    }

    @PostMapping("/login")
    public MotoristaSessaoResponse login(@Valid @RequestBody LoginMotoristaRequest req) {
        return acessos.login(req.usuario(), req.senha());
    }

    /** Mapa motoristaId -> usuário de login, só para os motoristas que já têm acesso criado. */
    @GetMapping("/acessos")
    public java.util.Map<Long, String> acessosCriados() {
        return acessos.usuariosPorMotorista();
    }

    @PostMapping("/{id}/acesso")
    @Transactional
    public ResponseEntity<Void> provisionar(@PathVariable Long id, @Valid @RequestBody CriarAcessoMotoristaRequest req) {
        acessos.provisionar(id, req.usuario(), req.senha());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PostMapping
    @Transactional
    public ResponseEntity<Motorista> criar(@Valid @RequestBody Motorista m) {
        m.setId(null);
        m.setDisponivel(true);
        return ResponseEntity.status(201).body(repository.save(m));
    }

    @Override
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Motorista> atualizar(@PathVariable Long id, @Valid @RequestBody Motorista body) {
        Motorista atual = repository.findById(id).orElse(null);
        if (atual == null) return ResponseEntity.notFound().build();
        if (!atual.isDisponivel()) {
            throw new ConflitoException("O motorista está escalado em uma viagem. Edite o cadastro depois que a viagem terminar ou for cancelada.");
        }
        body.setId(id);
        body.setDisponivel(true);
        return ResponseEntity.ok(repository.save(body));
    }

    @Override
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        Motorista atual = repository.findById(id).orElse(null);
        if (atual == null) return ResponseEntity.notFound().build();
        if (!atual.isDisponivel()) {
            throw new ConflitoException("O motorista está escalado em uma viagem e não pode ser excluído agora.");
        }
        acessos.removerAcesso(id); // login e sessões pertencem ao motorista; saem junto com ele
        return super.excluir(id);
    }
}
