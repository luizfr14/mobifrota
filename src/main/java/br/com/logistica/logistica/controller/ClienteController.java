package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.model.Cliente;
import br.com.logistica.logistica.repository.ClienteRepository;
import br.com.logistica.logistica.service.HereRoutingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController extends CrudController<Cliente> {
    private final HereRoutingService geo;

    public ClienteController(ClienteRepository r, HereRoutingService geo) {
        super(r, Cliente::setId);
        this.geo = geo;
    }

    @Override
    @PostMapping
    @Transactional
    public ResponseEntity<Cliente> criar(@Valid @RequestBody Cliente body) {
        geocodificar(body);
        return super.criar(body);
    }

    @Override
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Cliente> atualizar(@PathVariable Long id, @Valid @RequestBody Cliente body) {
        geocodificar(body);
        return super.atualizar(id, body);
    }

    /** Coordenadas não são digitadas: vêm do HERE (se configurado) e servem à sugestão de viagens e à rota. */
    private void geocodificar(Cliente body) {
        var e = body.getEndereco();
        if (e == null) return;
        e.setLatitude(null);
        e.setLongitude(null);
        geo.geocodificar(e).ifPresent(p -> { e.setLatitude(p.latitude()); e.setLongitude(p.longitude()); });
    }
}
