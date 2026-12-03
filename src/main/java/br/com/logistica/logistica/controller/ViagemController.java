package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.dto.*;
import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.model.enums.CategoriaCnh;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.model.enums.StatusSolicitacao;
import br.com.logistica.logistica.repository.*;
import br.com.logistica.logistica.service.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Ciclo de vida da viagem (Solicitacao):
 * PENDENTE → planejar (ALOCADA) → confirmar carregamento → escalar motorista → despachar (EM_TRANSITO)
 * → entregas e retorno confirmados pelo motorista (CONCLUIDA). Antes do despacho é possível cancelar.
 */
@RestController
@RequestMapping("/api/viagens")
public class ViagemController {
    private final SolicitacaoRepository viagens;
    private final CargaRepository cargas;
    private final CaminhaoRepository caminhoes;
    private final MotoristaRepository motoristas;
    private final OcorrenciaRepository ocorrencias;
    private final ParadaViagemRepository paradas;
    private final ComprovanteEntregaRepository comprovantes;
    private final ComprovanteAnexoRepository anexos;
    private final RastreamentoPosicaoRepository rastreamento;
    private final HereRoutingService roteador;
    private final CapacidadeService capacidade;
    private final PrevisaoChegadaService previsao;
    private final SugestaoViagemService sugestao;

    public ViagemController(SolicitacaoRepository viagens, CargaRepository cargas, CaminhaoRepository caminhoes,
                            MotoristaRepository motoristas, OcorrenciaRepository ocorrencias, ParadaViagemRepository paradas,
                            ComprovanteEntregaRepository comprovantes, ComprovanteAnexoRepository anexos,
                            RastreamentoPosicaoRepository rastreamento, HereRoutingService roteador,
                            CapacidadeService capacidade, PrevisaoChegadaService previsao, SugestaoViagemService sugestao) {
        this.viagens = viagens;
        this.cargas = cargas;
        this.caminhoes = caminhoes;
        this.motoristas = motoristas;
        this.ocorrencias = ocorrencias;
        this.paradas = paradas;
        this.comprovantes = comprovantes;
        this.anexos = anexos;
        this.rastreamento = rastreamento;
        this.roteador = roteador;
        this.capacidade = capacidade;
        this.previsao = previsao;
        this.sugestao = sugestao;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Solicitacao> listar() { return viagens.findAll(); }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<Solicitacao> buscar(@PathVariable Long id) {
        return viagens.findById(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Solicitacao> criar(@RequestBody Solicitacao v) {
        v.setId(null);
        v.setCaminhao(null);
        v.setMotorista(null);
        v.setDespachadaEm(null);
        v.setConcluidaEm(null);
        v.setStatus(StatusSolicitacao.PENDENTE);
        return ResponseEntity.status(201).body(viagens.save(v));
    }

    /**
     * Cria a viagem e calcula a rota numa única transação: se o planejamento falhar (HERE, capacidade,
     * prazo...), nada é gravado. Substitui o fluxo antigo "criar → planejar → cancelar se falhar",
     * que deixava viagens canceladas vazias na lista a cada tentativa.
     */
    @PostMapping("/planejar")
    @Transactional
    public ResponseEntity<Solicitacao> criarEPlanejar(@Valid @RequestBody NovaViagemRequest req) {
        Solicitacao v = new Solicitacao();
        v.setStatus(StatusSolicitacao.PENDENTE);
        v.setObservacao(req.observacao() == null || req.observacao().isBlank() ? null : req.observacao().trim());
        v = viagens.save(v);
        return planejar(v.getId(), new PlanejarViagemRequest(req.caminhaoId(), req.cargaIds()));
    }

    /** Sugestão automática de viagens para as cargas pendentes (não reserva nada). */
    @GetMapping("/sugestoes")
    public SugestaoViagemService.Resultado sugestoes() { return sugestao.sugerir(); }

    @GetMapping("/{id}/cargas")
    @Transactional(readOnly = true)
    public List<Carga> cargas(@PathVariable Long id) {
        obter(id);
        return cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
    }

    @GetMapping("/{id}/paradas")
    @Transactional(readOnly = true)
    public List<ParadaViagem> listarParadas(@PathVariable Long id) {
        obter(id);
        return paradas.findBySolicitacaoIdOrderByOrdemAsc(id);
    }

    /** Define caminhão e cargas e calcula a rota. O motorista é escolhido depois, como última etapa. */
    @PostMapping("/{id}/planejar")
    @Transactional
    public ResponseEntity<Solicitacao> planejar(@PathVariable Long id, @Valid @RequestBody PlanejarViagemRequest req) {
        Solicitacao v = obter(id);
        exigir(v.getStatus() == StatusSolicitacao.PENDENTE, "Somente uma solicitação pendente pode ser planejada.");
        Caminhao cam = caminhoes.findById(req.caminhaoId()).orElseThrow(() -> new RegraNegocioException("Caminhão não encontrado."));
        exigir(cam.isAtivo() && cam.getStatus() == StatusCaminhao.DISPONIVEL, "Caminhão indisponível.");
        List<Carga> escolhidas = req.cargaIds().stream().distinct()
                .map(cid -> cargas.findById(cid).orElseThrow(() -> new RegraNegocioException("Carga " + cid + " não encontrada.")))
                .toList();
        exigir(!escolhidas.isEmpty(), "Informe ao menos uma carga.");
        for (Carga c : escolhidas) {
            exigir(c.getSolicitacao() == null && c.getStatus() == StatusCarga.PENDENTE, "A carga \"" + c.getDescricao() + "\" já foi alocada.");
        }
        capacidade.validar(cam, escolhidas);

        HereRoutingService.RoutePlan rota = roteador.plan(cam, escolhidas);
        paradas.deleteBySolicitacaoId(id);
        v.setCaminhao(cam);
        v.setMotorista(null);
        v.setStatus(StatusSolicitacao.ALOCADA);
        v.setDistanciaKm(rota.distanceKm());
        viagens.save(v);
        cam.setStatus(StatusCaminhao.RESERVADO);

        Map<Long, Integer> ordemCargas = new HashMap<>();
        List<ParadaViagem> novas = new ArrayList<>();
        for (HereRoutingService.PlannedStop stop : rota.stops()) {
            if (stop.carga() != null) ordemCargas.put(stop.carga().getId(), stop.order());
            ParadaViagem p = new ParadaViagem();
            p.setSolicitacao(v);
            p.setCarga(stop.carga());
            p.setOrdem(stop.order());
            p.setTipo(stop.type());
            p.setEndereco(stop.address());
            p.setLatitude(stop.geo().latitude());
            p.setLongitude(stop.geo().longitude());
            p.setDistanciaTrechoMetros(stop.incomingLeg().distanceMeters());
            p.setDuracaoTrechoSegundos(stop.incomingLeg().durationSeconds());
            p.setPolylineTrecho(stop.incomingLeg().polyline());
            p.setAlertaRestricao(stop.incomingLeg().alerta() == null ? null : stop.incomingLeg().alerta().substring(0, Math.min(500, stop.incomingLeg().alerta().length())));
            p.setStatus(StatusParadaViagem.PENDENTE);
            novas.add(paradas.save(p));
        }
        // Previsão considerando saída imediata; é recalculada de novo no despacho (saída real).
        previsao.recalcular(novas, LocalDateTime.now());
        for (ParadaViagem p : novas) {
            Carga c = p.getCarga();
            if (c != null && c.getPrazoEntrega() != null && p.getPrevisaoChegada().toLocalDate().isAfter(c.getPrazoEntrega())) {
                throw new RegraNegocioException("Mesmo saindo agora, a rota chega depois do prazo da carga \"" + c.getDescricao() + "\""
                        + (p.getAvisoHorario() != null ? ", contando a espera pelo horário de recebimento do cliente." : "."));
            }
        }
        novas.stream().filter(p -> p.getTipo() == TipoParadaViagem.RETORNO_CD).findFirst()
                .ifPresent(p -> v.setDataPrevista(p.getPrevisaoChegada().toLocalDate()));
        for (Carga c : escolhidas) {
            c.setSolicitacao(v);
            c.setOrdemEntrega(ordemCargas.get(c.getId()));
            c.setStatus(StatusCarga.ALOCADA);
        }
        cargas.saveAll(escolhidas);
        long comAlerta = novas.stream().filter(p -> p.getAlertaRestricao() != null).count();
        if (comAlerta > 0) registrar(v, null, "Rota calculada com " + comAlerta + " trecho(s) com restrição para o caminhão. Confira antes de despachar.");
        long foraDoHorario = novas.stream().filter(p -> p.getAvisoHorario() != null).count();
        if (foraDoHorario > 0) registrar(v, null, avisoForaDoHorario(foraDoHorario) + " Confira antes de despachar.");
        return ResponseEntity.ok(viagens.save(v));
    }

    @PostMapping("/{id}/carregamento")
    @Transactional
    public ResponseEntity<List<Carga>> confirmarCarregamento(@PathVariable Long id) {
        Solicitacao v = obter(id);
        exigir(v.getStatus() == StatusSolicitacao.ALOCADA, "A viagem deve estar planejada antes do carregamento.");
        List<Carga> cs = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
        exigir(!cs.isEmpty(), "Viagem sem cargas para conferir.");
        cs.forEach(c -> c.setStatus(StatusCarga.CARREGADA));
        return ResponseEntity.ok(cargas.saveAll(cs));
    }

    @PostMapping("/{id}/motorista")
    @Transactional
    public ResponseEntity<Solicitacao> atribuirMotorista(@PathVariable Long id, @Valid @RequestBody MotoristaViagemRequest req) {
        Solicitacao v = obter(id);
        exigir(v.getStatus() == StatusSolicitacao.ALOCADA, "A rota deve ser planejada antes de escalar o motorista.");
        exigir(!paradas.findBySolicitacaoIdOrderByOrdemAsc(id).isEmpty(), "A viagem não possui uma rota calculada.");
        List<Carga> cs = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
        exigir(!cs.isEmpty() && cs.stream().allMatch(c -> c.getStatus() == StatusCarga.CARREGADA),
                "Confira e confirme o carregamento antes de escalar o motorista.");
        Motorista m = motoristas.findById(req.motoristaId()).orElseThrow(() -> new RegraNegocioException("Motorista não encontrado."));
        Motorista anterior = v.getMotorista();
        if (anterior != null && anterior.getId().equals(m.getId())) return ResponseEntity.ok(v);
        exigir(apto(m) && m.isDisponivel(), "Motorista inativo, ocupado ou com CNH vencida.");
        // Caminhão exige CNH C, D ou E (CTB, art. 143); a categoria B só habilita veículos de até 3,5 t.
        exigir(m.getCnhCategoria() != null && m.getCnhCategoria() != CategoriaCnh.B,
                "A CNH categoria B não habilita a dirigir caminhão. Escolha um motorista com CNH C, D ou E.");
        if (anterior != null) {
            anterior.setDisponivel(anterior.isAtivo());
            motoristas.save(anterior);
        }
        m.setDisponivel(false);
        motoristas.save(m);
        v.setMotorista(m);
        return ResponseEntity.ok(viagens.save(v));
    }

    @GetMapping("/{id}/cargas-compativeis")
    @Transactional(readOnly = true)
    public List<Carga> compatibilidade(@PathVariable Long id) {
        Solicitacao v = obter(id);
        List<Carga> base = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
        if (base.isEmpty() || v.getCaminhao() == null) return List.of();
        return cargas.findByStatusAndSolicitacaoIsNull(StatusCarga.PENDENTE).stream()
                .filter(c -> { List<Carga> teste = new ArrayList<>(base); teste.add(c); return capacidade.cabe(v.getCaminhao(), teste); })
                .toList();
    }

    @GetMapping("/cargas/{cargaId}/caminhoes-compativeis")
    @Transactional(readOnly = true)
    public List<Caminhao> caminhoesCompativeis(@PathVariable Long cargaId) {
        Carga c = cargas.findById(cargaId).orElseThrow(() -> new RegraNegocioException("Carga não encontrada."));
        return caminhoes.findAll().stream()
                .filter(t -> t.isAtivo() && t.getStatus() == StatusCaminhao.DISPONIVEL)
                .filter(t -> capacidade.cabe(t, List.of(c)))
                .toList();
    }

    @PostMapping("/{id}/despachar")
    @Transactional
    public ResponseEntity<Solicitacao> despachar(@PathVariable Long id) {
        Solicitacao v = obter(id);
        exigir(v.getStatus() == StatusSolicitacao.ALOCADA, "Viagem precisa estar planejada.");
        exigir(v.getMotorista() != null, "Escale o motorista antes do despacho.");
        exigir(apto(v.getMotorista()), "O motorista deixou de estar apto para a viagem (inativo ou CNH vencida).");
        // Confere a categoria de novo: o cadastro pode ter mudado depois da escala (CTB, art. 143).
        exigir(v.getMotorista().getCnhCategoria() != null && v.getMotorista().getCnhCategoria() != CategoriaCnh.B,
                "A CNH categoria B não habilita a dirigir caminhão. Escale um motorista com CNH C, D ou E.");
        exigir(v.getCaminhao().getStatus() == StatusCaminhao.RESERVADO, "Caminhão não está reservado para esta viagem.");
        List<Carga> cs = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
        exigir(!cs.isEmpty(), "Viagem sem cargas.");
        exigir(cs.stream().allMatch(c -> c.getStatus() == StatusCarga.CARREGADA), "Todas as cargas devem ser conferidas e carregadas antes do despacho.");
        exigir(paradas.findBySolicitacaoIdOrderByOrdemAsc(id).stream().anyMatch(p -> p.getTipo() == TipoParadaViagem.RETORNO_CD), "Rota de retorno ao CD ausente.");
        cs.forEach(c -> c.setStatus(StatusCarga.EM_TRANSITO));
        cargas.saveAll(cs);
        LocalDateTime agora = LocalDateTime.now();
        v.setStatus(StatusSolicitacao.EM_TRANSITO);
        v.setDespachadaEm(agora);
        v.getCaminhao().setStatus(StatusCaminhao.EM_VIAGEM);
        v.getMotorista().setDisponivel(false);
        previsao.recalcular(id, agora); // previsões passam a contar da saída real
        List<ParadaViagem> rota = paradas.findBySolicitacaoIdOrderByOrdemAsc(id);
        rota.stream().filter(p -> p.getTipo() == TipoParadaViagem.RETORNO_CD).findFirst()
                .ifPresent(p -> v.setDataPrevista(p.getPrevisaoChegada().toLocalDate()));
        long foraDoHorario = rota.stream().filter(p -> p.getAvisoHorario() != null).count();
        // Fora do horário do cliente não impede o despacho: fica registrado e o motorista decide onde parar.
        registrar(v, null, "Viagem despachada com " + v.getMotorista().getNome() + " no caminhão " + v.getCaminhao().getPlaca() + "."
                + (foraDoHorario > 0 ? " " + avisoForaDoHorario(foraDoHorario) : ""));
        return ResponseEntity.ok(viagens.save(v));
    }

    @PostMapping("/{id}/cancelar")
    @Transactional
    public ResponseEntity<Solicitacao> cancelar(@PathVariable Long id) {
        Solicitacao v = obter(id);
        exigir(v.getStatus() == StatusSolicitacao.PENDENTE || v.getStatus() == StatusSolicitacao.ALOCADA,
                "Não é possível cancelar uma viagem que já saiu do CD.");
        if (v.getCaminhao() != null && v.getCaminhao().getStatus() == StatusCaminhao.RESERVADO) v.getCaminhao().setStatus(StatusCaminhao.DISPONIVEL);
        if (v.getMotorista() != null) v.getMotorista().setDisponivel(v.getMotorista().isAtivo());
        List<Carga> cs = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id);
        for (Carga c : cs) {
            c.setSolicitacao(null);
            c.setOrdemEntrega(null);
            c.setStatus(StatusCarga.PENDENTE);
        }
        cargas.saveAll(cs);
        paradas.deleteBySolicitacaoId(id);
        v.setCaminhao(null);
        v.setMotorista(null);
        v.setStatus(StatusSolicitacao.CANCELADA);
        return ResponseEntity.ok(viagens.save(v));
    }

    @GetMapping("/{id}/comprovantes-entrega")
    @Transactional(readOnly = true)
    public List<ComprovanteEntregaResponse> comprovantesEntrega(@PathVariable Long id) {
        obter(id);
        List<ComprovanteEntrega> lista = comprovantes.findBySolicitacaoIdOrderByEntregueEmAsc(id);
        Map<Long, Set<ComprovanteAnexo.Tipo>> tipos = new HashMap<>();
        if (!lista.isEmpty()) {
            for (Object[] linha : anexos.tiposPorComprovante(lista.stream().map(ComprovanteEntrega::getId).toList())) {
                tipos.computeIfAbsent((Long) linha[0], k -> EnumSet.noneOf(ComprovanteAnexo.Tipo.class)).add((ComprovanteAnexo.Tipo) linha[1]);
            }
        }
        return lista.stream().map(c -> ComprovanteEntregaResponse.de(c, tipos.getOrDefault(c.getId(), Set.of()))).toList();
    }

    @GetMapping("/{id}/posicoes")
    @Transactional(readOnly = true)
    public List<PosicaoViagemResponse> posicoes(@PathVariable Long id) {
        obter(id);
        // Posições são gravadas em UTC; o offset explícito evita que o navegador as leia como horário local (+3h).
        return rastreamento.findBySolicitacaoIdOrderByRecebidaEmAsc(id).stream()
                .map(p -> new PosicaoViagemResponse(p.getId(), p.getMotorista().getId(), p.getLatitude(), p.getLongitude(), p.getPrecisaoMetros(),
                        p.getCapturadaEm().atOffset(ZoneOffset.UTC), p.getRecebidaEm().atOffset(ZoneOffset.UTC)))
                .toList();
    }

    @PostMapping("/{id}/ocorrencias")
    @Transactional
    public ResponseEntity<Ocorrencia> ocorrencia(@PathVariable Long id, @Valid @RequestBody OcorrenciaRequest req) {
        Solicitacao v = obter(id);
        Carga carga = null;
        if (req.cargaId() != null) {
            carga = cargas.findById(req.cargaId()).orElseThrow(() -> new RegraNegocioException("Carga não encontrada."));
            exigir(carga.getSolicitacao() != null && carga.getSolicitacao().getId().equals(id), "Carga não pertence à viagem.");
        }
        return ResponseEntity.status(201).body(registrar(v, carga, req.descricao()));
    }

    @GetMapping("/{id}/ocorrencias")
    @Transactional(readOnly = true)
    public List<Ocorrencia> ocorrencias(@PathVariable Long id) {
        obter(id);
        return ocorrencias.findBySolicitacaoIdOrderByRegistradaEmAsc(id);
    }

    /**
     * Encerra uma viagem já despachada (quebra, acidente, despacho errado...). Diferente de cancelar:
     * o que foi entregue continua entregue; as cargas não entregues voltam para a fila (a mercadoria
     * retorna ao CD) e podem ser planejadas de novo. Caminhão e motorista são liberados.
     */
    @PostMapping("/{id}/encerrar")
    @Transactional
    public ResponseEntity<Solicitacao> encerrar(@PathVariable Long id, @Valid @RequestBody EncerrarViagemRequest req) {
        Solicitacao v = viagens.findByIdForUpdate(id).orElseThrow(() -> new RegraNegocioException("Viagem não encontrada."));
        exigir(v.getStatus() == StatusSolicitacao.EM_TRANSITO, "Só viagens em trânsito podem ser encerradas. Antes do despacho, use Cancelar.");
        List<Carga> pendentes = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(id).stream()
                .filter(c -> c.getStatus() != StatusCarga.ENTREGUE).toList();
        for (Carga c : pendentes) {
            c.setSolicitacao(null);
            c.setOrdemEntrega(null);
            c.setStatus(StatusCarga.PENDENTE);
        }
        cargas.saveAll(pendentes);
        if (v.getCaminhao() != null) v.getCaminhao().setStatus(req.caminhaoEmManutencao() ? StatusCaminhao.MANUTENCAO : StatusCaminhao.DISPONIVEL);
        if (v.getMotorista() != null) v.getMotorista().setDisponivel(v.getMotorista().isAtivo());
        v.setStatus(StatusSolicitacao.ENCERRADA);
        v.setConcluidaEm(LocalDateTime.now());
        registrar(v, null, "Viagem encerrada antes do fim. Motivo: " + req.motivo().trim()
                + (pendentes.isEmpty() ? "" : " " + pendentes.size() + " carga(s) não entregue(s) voltaram para a fila.")
                + (req.caminhaoEmManutencao() ? " Caminhão enviado para manutenção." : ""));
        return ResponseEntity.ok(viagens.save(v));
    }

    private Ocorrencia registrar(Solicitacao v, Carga carga, String descricao) {
        Ocorrencia o = new Ocorrencia();
        o.setSolicitacao(v);
        o.setCarga(carga);
        o.setDescricao(descricao);
        o.setAutor(UsuarioService.autorAtual()); // quem fez: usuário logado na logística
        return ocorrencias.save(o);
    }

    private static String avisoForaDoHorario(long quantidade) {
        return quantidade + " entrega(s) com chegada fora do horário de recebimento do cliente: o motorista aguarda a abertura"
                + " (as previsões já consideram a espera).";
    }

    private static boolean apto(Motorista m) {
        return m.isAtivo() && m.getCnhValidade() != null && !m.getCnhValidade().isBefore(LocalDate.now());
    }

    private Solicitacao obter(Long id) {
        return viagens.findById(id).orElseThrow(() -> new RegraNegocioException("Viagem não encontrada."));
    }

    private static void exigir(boolean ok, String mensagem) {
        if (!ok) throw new RegraNegocioException(mensagem);
    }
}
