package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.model.Fornecedor;
import br.com.logistica.logistica.repository.FornecedorRepository;
import br.com.logistica.logistica.service.HereRoutingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/fornecedores")
public class FornecedorController extends CrudController<Fornecedor> {
    private final HereRoutingService geo;

    public FornecedorController(FornecedorRepository r, HereRoutingService geo) {
        super(r, Fornecedor::setId);
        this.geo = geo;
    }

    @Override
    @PostMapping
    @Transactional
    public ResponseEntity<Fornecedor> criar(@Valid @RequestBody Fornecedor body) {
        geocodificar(body);
        return super.criar(body);
    }

    @Override
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Fornecedor> atualizar(@PathVariable Long id, @Valid @RequestBody Fornecedor body) {
        geocodificar(body);
        return super.atualizar(id, body);
    }

    /** Coordenadas não são digitadas: vêm do HERE (se configurado) e servem à sugestão de viagens e à rota. */
    private void geocodificar(Fornecedor body) {
        var e = body.getEndereco();
        if (e == null) return;
        e.setLatitude(null);
        e.setLongitude(null);
        geo.geocodificar(e).ifPresent(p -> { e.setLatitude(p.latitude()); e.setLongitude(p.longitude()); });
    }
}
