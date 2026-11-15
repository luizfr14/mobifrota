package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.model.Caminhao;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.repository.CaminhaoRepository;
import br.com.logistica.logistica.service.ConflitoException;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/caminhoes")
public class CaminhaoController extends CrudController<Caminhao> {
    public CaminhaoController(CaminhaoRepository r) { super(r, Caminhao::setId); }

    @Override
    @PostMapping
    @Transactional
    public ResponseEntity<Caminhao> criar(@Valid @RequestBody Caminhao c) {
        c.setId(null);
        c.setStatus(StatusCaminhao.DISPONIVEL);
        return ResponseEntity.status(201).body(repository.save(c));
    }

    @Override
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Caminhao> atualizar(@PathVariable Long id, @Valid @RequestBody Caminhao body) {
        Caminhao atual = repository.findById(id).orElse(null);
        if (atual == null) return ResponseEntity.notFound().build();
        if (atual.getStatus() != StatusCaminhao.DISPONIVEL && atual.getStatus() != StatusCaminhao.MANUTENCAO) {
            throw new ConflitoException("O caminhão está reservado ou em viagem. Edite-o depois que a viagem terminar ou for cancelada.");
        }
        body.setId(id);
        // O status operacional é controlado pelo fluxo da viagem; aqui só se alterna entre disponível e manutenção.
        body.setStatus(body.getStatus() == StatusCaminhao.MANUTENCAO ? StatusCaminhao.MANUTENCAO : StatusCaminhao.DISPONIVEL);
        return ResponseEntity.ok(repository.save(body));
    }
}
