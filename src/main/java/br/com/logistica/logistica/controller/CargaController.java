package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.model.Carga;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.repository.CargaRepository;
import br.com.logistica.logistica.service.ConflitoException;
import br.com.logistica.logistica.service.HereRoutingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cargas")
public class CargaController extends CrudController<Carga> {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final HereRoutingService geo;

    public CargaController(CargaRepository r, HereRoutingService geo) {
        super(r, Carga::setId);
        this.geo = geo;
    }

    @Override
    @PostMapping
    @Transactional
    public ResponseEntity<Carga> criar(@Valid @RequestBody Carga c) {
        c.setId(null);
        c.setStatus(StatusCarga.PENDENTE);
        c.setSolicitacao(null);
        c.setOrdemEntrega(null);
        c.setCodigoRastreio(novoCodigoRastreio());
        geocodificar(c);
        return ResponseEntity.status(201).body(repository.save(c));
    }

    @Override
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Carga> atualizar(@PathVariable Long id, @Valid @RequestBody Carga body) {
        Carga atual = repository.findById(id).orElse(null);
        if (atual == null) return ResponseEntity.notFound().build();
        if (atual.getStatus() != StatusCarga.PENDENTE || atual.getSolicitacao() != null) {
            throw new ConflitoException("Esta carga já faz parte de uma viagem e não pode mais ser editada.");
        }
        body.setId(id);
        body.setStatus(StatusCarga.PENDENTE);
        body.setSolicitacao(null);
        body.setOrdemEntrega(null);
        body.setCodigoRastreio(atual.getCodigoRastreio()); // o link já enviado ao cliente continua valendo
        geocodificar(body);
        return ResponseEntity.ok(repository.save(body));
    }

    @Override
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        Carga atual = repository.findById(id).orElse(null);
        if (atual == null) return ResponseEntity.notFound().build();
        if (atual.getSolicitacao() != null) {
            throw new ConflitoException("Esta carga faz parte de uma viagem. Cancele a viagem antes de excluí-la.");
        }
        return super.excluir(id);
    }

    @GetMapping("/pendentes")
    @Transactional(readOnly = true)
    public List<Carga> pendentes() {
        return ((CargaRepository) repository).findByStatusAndSolicitacaoIsNull(StatusCarga.PENDENTE);
    }

    /** Código do link público de rastreio (gera para cargas antigas, criadas antes desta funcionalidade). */
    @GetMapping("/{id}/rastreio")
    @Transactional
    public ResponseEntity<Map<String, String>> rastreio(@PathVariable Long id) {
        Carga carga = repository.findById(id).orElse(null);
        if (carga == null) return ResponseEntity.notFound().build();
        if (carga.getCodigoRastreio() == null) {
            carga.setCodigoRastreio(novoCodigoRastreio());
            repository.save(carga);
        }
        return ResponseEntity.ok(Map.of("codigo", carga.getCodigoRastreio()));
    }

    /** 128 bits aleatórios: inviável adivinhar ou enumerar links de outros clientes. */
    private static String novoCodigoRastreio() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void geocodificar(Carga c) {
        var e = c.getEnderecoEntrega();
        if (e == null) return;
        e.setLatitude(null);
        e.setLongitude(null);
        geo.geocodificar(e).ifPresent(p -> { e.setLatitude(p.latitude()); e.setLongitude(p.longitude()); });
    }
}
