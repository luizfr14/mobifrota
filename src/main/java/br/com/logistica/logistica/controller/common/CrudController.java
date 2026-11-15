package br.com.logistica.logistica.controller.common;

import br.com.logistica.logistica.service.ConflitoException;
import jakarta.persistence.PersistenceException;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.BiConsumer;

/** CRUD padrão (listar, buscar, criar, atualizar, excluir) reaproveitado pelos cadastros simples. */
public abstract class CrudController<T> {
    protected final JpaRepository<T, Long> repository;
    private final BiConsumer<T, Long> idSetter;

    protected CrudController(JpaRepository<T, Long> repository, BiConsumer<T, Long> idSetter) {
        this.repository = repository;
        this.idSetter = idSetter;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<T> listar() { return repository.findAll(); }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<T> buscar(@PathVariable Long id) {
        return repository.findById(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<T> criar(@Valid @RequestBody T body) {
        idSetter.accept(body, null);
        return ResponseEntity.status(201).body(repository.save(body));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<T> atualizar(@PathVariable Long id, @Valid @RequestBody T body) {
        if (!repository.existsById(id)) return ResponseEntity.notFound().build();
        idSetter.accept(body, id);
        return ResponseEntity.ok(repository.save(body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        if (!repository.existsById(id)) return ResponseEntity.notFound().build();
        try {
            repository.deleteById(id);
            repository.flush(); // força a checagem de vínculos aqui, para devolver 409 em vez de 500
        } catch (DataAccessException | PersistenceException | IllegalStateException e) {
            throw new ConflitoException("Não é possível excluir: este registro está vinculado a outros cadastros ou viagens. Desative-o em vez de excluir.");
        }
        return ResponseEntity.noContent().build();
    }
}
