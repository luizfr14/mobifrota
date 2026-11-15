package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.model.CentroDistribuicao;
import br.com.logistica.logistica.repository.CentroDistribuicaoRepository;
import br.com.logistica.logistica.service.HereRoutingService;
import br.com.logistica.logistica.service.RegraNegocioException;
import br.com.logistica.logistica.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * Centro de distribuição da empresa. Qualquer usuário da logística consulta; só o administrador altera
 * (regra em SecurityConfiguration). O endereço é sempre conferido na HERE antes de salvar, porque toda rota
 * sai e volta dele: um CD errado estraga todas as viagens.
 */
@RestController
@RequestMapping("/api/centro-distribuicao")
public class CentroDistribuicaoController {
    private final CentroDistribuicaoRepository repo;
    private final HereRoutingService here;

    public CentroDistribuicaoController(CentroDistribuicaoRepository repo, HereRoutingService here) {
        this.repo = repo;
        this.here = here;
    }

    /** 200 com o CD, ou 204 se ainda não foi cadastrado. */
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<CentroDistribuicao> buscar() {
        return repo.findFirstByOrderByIdAsc().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    @Transactional
    public CentroDistribuicao salvar(@Valid @RequestBody CentroDistribuicao body) {
        if (!here.configurado()) {
            throw new RegraNegocioException("Configure a chave HERE (here.api-key) no backend para validar o endereço do CD.");
        }
        var e = body.getEndereco();
        // Sem coordenada, sem rota: se a HERE não confirmar o endereço, o CD não é salvo.
        var ponto = here.geocodificar(e).orElseThrow(() ->
                new RegraNegocioException("Não foi possível confirmar o endereço do CD na HERE agora. Tente de novo em instantes."));
        e.setLatitude(ponto.latitude());
        e.setLongitude(ponto.longitude());
        CentroDistribuicao cd = repo.findFirstByOrderByIdAsc().orElseGet(CentroDistribuicao::new);
        cd.setNome(body.getNome().trim());
        cd.setEndereco(e);
        cd.setAtualizadoEm(LocalDateTime.now());
        cd.setAtualizadoPor(UsuarioService.autorAtual());
        return repo.save(cd);
    }
}
