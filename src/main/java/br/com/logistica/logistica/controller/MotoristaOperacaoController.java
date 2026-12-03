package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.dto.*;
import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.model.enums.StatusSolicitacao;
import br.com.logistica.logistica.repository.*;
import br.com.logistica.logistica.security.MotoristaPrincipal;
import br.com.logistica.logistica.service.ImagemDataUrl;
import br.com.logistica.logistica.service.MotoristaAcessoService;
import br.com.logistica.logistica.service.PrevisaoChegadaService;
import br.com.logistica.logistica.service.RegraNegocioException;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Operações do app do motorista (autenticado por token Bearer). */
@RestController
@RequestMapping("/api/motorista")
public class MotoristaOperacaoController {
    private static final int MAX_ASSINATURA_BYTES = 300 * 1024;
    private static final int MAX_FOTO_BYTES = 2 * 1024 * 1024;

    private final MotoristaAcessoService acessos;
    private final SolicitacaoRepository viagens;
    private final CargaRepository cargas;
    private final ParadaViagemRepository paradas;
    private final RastreamentoPosicaoRepository posicoes;
    private final ComprovanteEntregaRepository comprovantes;
    private final ComprovanteAnexoRepository anexos;
    private final OcorrenciaRepository ocorrencias;
    private final PrevisaoChegadaService previsao;
    private final int idadeMaximaGps;
    private final double precisaoMaximaGps;
    private final double raioChegada;

    public MotoristaOperacaoController(MotoristaAcessoService acessos, SolicitacaoRepository viagens, CargaRepository cargas,
                                       ParadaViagemRepository paradas, RastreamentoPosicaoRepository posicoes,
                                       ComprovanteEntregaRepository comprovantes, ComprovanteAnexoRepository anexos,
                                       OcorrenciaRepository ocorrencias, PrevisaoChegadaService previsao,
                                       @Value("${tms.driver-max-gps-age-seconds:120}") int idadeMaximaGps,
                                       @Value("${tms.driver-max-gps-accuracy-meters:100}") double precisaoMaximaGps,
                                       @Value("${tms.arrival-radius-meters:150}") double raioChegada) {
        this.acessos = acessos;
        this.viagens = viagens;
        this.cargas = cargas;
        this.paradas = paradas;
        this.posicoes = posicoes;
        this.comprovantes = comprovantes;
        this.anexos = anexos;
        this.ocorrencias = ocorrencias;
        this.previsao = previsao;
        this.idadeMaximaGps = idadeMaximaGps;
        this.precisaoMaximaGps = precisaoMaximaGps;
        this.raioChegada = raioChegada;
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal MotoristaPrincipal principal) {
        acessos.logout(principal.sessaoId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/viagem-atual")
    @Transactional(readOnly = true)
    public ResponseEntity<ViagemMotoristaResponse> viagemAtual(@AuthenticationPrincipal MotoristaPrincipal principal) {
        List<Solicitacao> ativas = viagens.findByMotoristaIdAndStatusIn(principal.motoristaId(), List.of(StatusSolicitacao.EM_TRANSITO));
        if (ativas.isEmpty()) return ResponseEntity.noContent().build();
        exigir(ativas.size() == 1, "Motorista associado a mais de uma viagem em andamento.");
        Solicitacao v = ativas.get(0);
        List<ParadaViagem> rota = paradas.findBySolicitacaoIdOrderByOrdemAsc(v.getId());
        ParadaViagem proxima = rota.stream().filter(p -> p.getStatus() == StatusParadaViagem.PENDENTE).findFirst().orElse(null);
        List<ViagemMotoristaResponse.ParadaMotorista> resposta = rota.stream().map(p -> {
            Carga c = p.getCarga();
            return new ViagemMotoristaResponse.ParadaMotorista(p.getId(), p.getOrdem(), p.getTipo().name(),
                    c == null ? null : c.getId(), c == null ? null : c.getDescricao(), c == null ? null : c.getCliente().getNome(),
                    p.getEndereco(), p.getLatitude(), p.getLongitude(), p.getStatus().name(), p.getPrevisaoChegada(),
                    c == null ? null : c.getStatus(), p.getPolylineTrecho(), p.getAlertaRestricao(), p.getAvisoHorario());
        }).toList();
        RastreamentoPosicao ultima = posicoes.findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(v.getId(), principal.motoristaId()).orElse(null);
        var posAtual = ultima == null ? null
                : new ViagemMotoristaResponse.PosicaoAtual(ultima.getLatitude(), ultima.getLongitude(), ultima.getCapturadaEm().atOffset(ZoneOffset.UTC));
        return ResponseEntity.ok(new ViagemMotoristaResponse(v.getId(), v.getStatus().name(), resposta, proxima == null ? null : proxima.getId(), posAtual));
    }

    @PostMapping("/posicao")
    @Transactional
    public ResponseEntity<Map<String, Object>> registrarPosicao(@AuthenticationPrincipal MotoristaPrincipal principal,
                                                                @Valid @RequestBody PosicaoMotoristaRequest req) {
        Solicitacao v = travarViagem(viagemEmCurso(principal.motoristaId()), principal.motoristaId());
        LocalDateTime agoraUtc = LocalDateTime.now(ZoneOffset.UTC);
        validarPosicao(req, agoraUtc);
        RastreamentoPosicao anterior = posicoes.findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(v.getId(), principal.motoristaId()).orElse(null);
        LocalDateTime capturadaUtc = req.capturadaEm().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        exigir(anterior == null || capturadaUtc.isAfter(anterior.getCapturadaEm()), "Posição repetida ou atrasada.");
        RastreamentoPosicao p = new RastreamentoPosicao();
        p.setSolicitacao(v);
        p.setMotorista(v.getMotorista());
        p.setLatitude(req.latitude());
        p.setLongitude(req.longitude());
        p.setPrecisaoMetros(req.precisaoMetros());
        p.setCapturadaEm(capturadaUtc);
        p.setRecebidaEm(agoraUtc);
        p = posicoes.save(p);
        return ResponseEntity.status(201).body(Map.of("id", p.getId(), "capturadaEm", p.getCapturadaEm().atOffset(ZoneOffset.UTC),
                "recebidaEm", p.getRecebidaEm().atOffset(ZoneOffset.UTC)));
    }

    /**
     * Confirma a próxima entrega. Exige: posição GPS recente dentro do raio da parada, nome do recebedor e
     * assinatura. Foto (mercadoria/canhoto) é opcional. O GPS sozinho nunca marca entrega.
     */
    @PostMapping("/cargas/{cargaId}/confirmar-entrega")
    @Transactional
    public ResponseEntity<ComprovanteEntregaResponse> confirmarEntrega(@AuthenticationPrincipal MotoristaPrincipal principal,
                                                                       @PathVariable Long cargaId,
                                                                       @Valid @RequestBody ConfirmarEntregaRequest req) {
        // Trava a viagem para serializar confirmações (evita comprovante duplicado em cliques repetidos).
        Solicitacao v = travarViagem(viagemEmCurso(principal.motoristaId()), principal.motoristaId());
        ParadaViagem parada = paradas.findFirstBySolicitacaoIdAndStatusOrderByOrdemAsc(v.getId(), StatusParadaViagem.PENDENTE)
                .orElseThrow(() -> new RegraNegocioException("Não há paradas pendentes."));
        exigir(parada.getTipo() == TipoParadaViagem.ENTREGA && parada.getCarga() != null && parada.getCarga().getId().equals(cargaId),
                "A carga não é a próxima entrega prevista.");
        Carga carga = cargas.findById(cargaId).orElseThrow(() -> new RegraNegocioException("Carga não encontrada."));
        exigir(carga.getStatus() == StatusCarga.EM_TRANSITO, "Carga não está em trajeto.");
        RastreamentoPosicao posicao = posicoes.findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(v.getId(), principal.motoristaId())
                .orElseThrow(() -> new RegraNegocioException("Registre uma posição GPS válida antes da entrega."));
        validarPosicaoSalva(posicao);
        double dist = distancia(posicao.getLatitude(), posicao.getLongitude(), parada.getLatitude(), parada.getLongitude());
        exigir(dist <= raioChegada, "Você está a " + Math.round(dist) + " m do ponto de entrega; aproxime-se (limite: " + Math.round(raioChegada) + " m).");
        // Decodifica antes de alterar qualquer estado: imagem inválida não deixa entrega pela metade.
        ImagemDataUrl.Imagem assinatura = ImagemDataUrl.decodificar(req.assinatura(), MAX_ASSINATURA_BYTES, "Assinatura");
        ImagemDataUrl.Imagem foto = req.foto() == null || req.foto().isBlank() ? null : ImagemDataUrl.decodificar(req.foto(), MAX_FOTO_BYTES, "Foto");

        LocalDateTime agora = LocalDateTime.now();
        carga.setStatus(StatusCarga.ENTREGUE);
        cargas.save(carga);
        parada.setStatus(StatusParadaViagem.CONCLUIDA);
        parada.setChegadaEm(agora);
        paradas.save(parada);

        ComprovanteEntrega comprovante = new ComprovanteEntrega();
        comprovante.setCarga(carga);
        comprovante.setSolicitacao(v);
        comprovante.setMotorista(v.getMotorista());
        comprovante.setPosicao(posicao);
        comprovante.setEntregueEm(agora);
        comprovante.setObservacao(vazioParaNulo(req.observacao()));
        comprovante.setNomeRecebedor(req.nomeRecebedor().trim());
        comprovante.setDocumentoRecebedor(vazioParaNulo(req.documentoRecebedor()));
        comprovante.setDistanciaMetros(BigDecimal.valueOf(dist).setScale(1, RoundingMode.HALF_UP));
        comprovante = comprovantes.save(comprovante);
        salvarAnexo(comprovante, ComprovanteAnexo.Tipo.ASSINATURA, assinatura, agora);
        if (foto != null) salvarAnexo(comprovante, ComprovanteAnexo.Tipo.FOTO, foto, agora);

        Ocorrencia o = new Ocorrencia();
        o.setSolicitacao(v);
        o.setCarga(carga);
        o.setDescricao("Entrega de \"" + carga.getDescricao() + "\" confirmada; recebido por " + comprovante.getNomeRecebedor() + ".");
        o.setAutor("Motorista " + v.getMotorista().getNome());
        ocorrencias.save(o);
        previsao.recalcular(v.getId(), agora); // próximas paradas partem daqui
        return ResponseEntity.status(201).body(ComprovanteEntregaResponse.de(comprovante,
                foto == null ? Set.of(ComprovanteAnexo.Tipo.ASSINATURA) : Set.of(ComprovanteAnexo.Tipo.ASSINATURA, ComprovanteAnexo.Tipo.FOTO)));
    }

    @PostMapping("/retorno/confirmar")
    @Transactional
    public ResponseEntity<Map<String, Object>> confirmarRetorno(@AuthenticationPrincipal MotoristaPrincipal principal) {
        Solicitacao v = travarViagem(viagemEmCurso(principal.motoristaId()), principal.motoristaId());
        List<Carga> cargasDaViagem = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(v.getId());
        exigir(!cargasDaViagem.isEmpty() && cargasDaViagem.stream().allMatch(c -> c.getStatus() == StatusCarga.ENTREGUE),
                "O retorno só pode ser confirmado após todas as entregas.");
        ParadaViagem parada = paradas.findFirstBySolicitacaoIdAndStatusOrderByOrdemAsc(v.getId(), StatusParadaViagem.PENDENTE)
                .orElseThrow(() -> new RegraNegocioException("Parada de retorno não encontrada."));
        exigir(parada.getTipo() == TipoParadaViagem.RETORNO_CD, "A próxima parada ainda é uma entrega.");
        RastreamentoPosicao posicao = posicoes.findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(v.getId(), principal.motoristaId())
                .orElseThrow(() -> new RegraNegocioException("Registre uma posição GPS válida no centro de distribuição."));
        validarPosicaoSalva(posicao);
        double dist = distancia(posicao.getLatitude(), posicao.getLongitude(), parada.getLatitude(), parada.getLongitude());
        exigir(dist <= raioChegada, "Você está a " + Math.round(dist) + " m do centro de distribuição.");
        LocalDateTime agora = LocalDateTime.now();
        parada.setStatus(StatusParadaViagem.CONCLUIDA);
        parada.setChegadaEm(agora);
        paradas.save(parada);
        v.setStatus(StatusSolicitacao.CONCLUIDA);
        v.setConcluidaEm(agora);
        v.getCaminhao().setStatus(StatusCaminhao.DISPONIVEL);
        Motorista motorista = v.getMotorista();
        motorista.setDisponivel(motorista.isAtivo() && motorista.getCnhValidade() != null && !motorista.getCnhValidade().isBefore(LocalDate.now()));
        Ocorrencia o = new Ocorrencia();
        o.setSolicitacao(v);
        o.setDescricao("Motorista e caminhão retornaram ao centro de distribuição; viagem concluída.");
        o.setAutor("Motorista " + v.getMotorista().getNome());
        ocorrencias.save(o);
        viagens.save(v);
        return ResponseEntity.ok(Map.of("viagemId", v.getId(), "status", v.getStatus().name(), "caminhaoDisponivel", true,
                "motoristaDisponivel", motorista.isDisponivel()));
    }

    private void salvarAnexo(ComprovanteEntrega comprovante, ComprovanteAnexo.Tipo tipo, ImagemDataUrl.Imagem imagem, LocalDateTime agora) {
        ComprovanteAnexo a = new ComprovanteAnexo();
        a.setComprovante(comprovante);
        a.setTipo(tipo);
        a.setContentType(imagem.contentType());
        a.setDados(imagem.dados());
        a.setCriadoEm(agora);
        anexos.save(a);
    }

    private Solicitacao viagemEmCurso(Long motoristaId) {
        List<Solicitacao> vs = viagens.findByMotoristaIdAndStatusIn(motoristaId, List.of(StatusSolicitacao.EM_TRANSITO));
        exigir(vs.size() == 1, vs.isEmpty() ? "Motorista não possui viagem em andamento." : "Motorista associado a mais de uma viagem em andamento.");
        return vs.get(0);
    }

    private Solicitacao travarViagem(Solicitacao encontrada, Long motoristaId) {
        Solicitacao v = viagens.findByIdForUpdate(encontrada.getId()).orElseThrow(() -> new RegraNegocioException("Viagem não encontrada."));
        exigir(v.getStatus() == StatusSolicitacao.EM_TRANSITO && v.getMotorista() != null && v.getMotorista().getId().equals(motoristaId),
                "Viagem não está atribuída ao motorista autenticado em trajeto.");
        return v;
    }

    private void validarPosicao(PosicaoMotoristaRequest p, LocalDateTime agoraUtc) {
        var capturada = p.capturadaEm().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        exigir(p.precisaoMetros().doubleValue() <= precisaoMaximaGps, "Precisão do GPS insuficiente (" + Math.round(p.precisaoMetros().doubleValue()) + " m). Vá para um local aberto.");
        exigir(!capturada.isAfter(agoraUtc.plusSeconds(30)), "Horário da posição está no futuro. Confira o relógio do celular.");
        exigir(!capturada.isBefore(agoraUtc.minusSeconds(idadeMaximaGps)), "Posição GPS antiga. Aguarde uma nova leitura do GPS.");
    }

    private void validarPosicaoSalva(RastreamentoPosicao p) {
        validarPosicao(new PosicaoMotoristaRequest(p.getLatitude(), p.getLongitude(), p.getPrecisaoMetros(), p.getCapturadaEm().atOffset(ZoneOffset.UTC)),
                LocalDateTime.now(ZoneOffset.UTC));
    }

    /** Distância em metros (fórmula de haversine). */
    static double distancia(BigDecimal lat1, BigDecimal lon1, BigDecimal lat2, BigDecimal lon2) {
        double r = 6371000d;
        double a = Math.toRadians(lat1.doubleValue()), b = Math.toRadians(lat2.doubleValue());
        double d = Math.toRadians(lat2.doubleValue() - lat1.doubleValue()), e = Math.toRadians(lon2.doubleValue() - lon1.doubleValue());
        double h = Math.sin(d / 2) * Math.sin(d / 2) + Math.cos(a) * Math.cos(b) * Math.sin(e / 2) * Math.sin(e / 2);
        return 2 * r * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    }

    private static String vazioParaNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static void exigir(boolean ok, String msg) {
        if (!ok) throw new RegraNegocioException(msg);
    }
}
