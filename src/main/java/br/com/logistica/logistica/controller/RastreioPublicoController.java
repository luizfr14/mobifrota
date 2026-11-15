package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.repository.CargaRepository;
import br.com.logistica.logistica.repository.ComprovanteEntregaRepository;
import br.com.logistica.logistica.repository.ParadaViagemRepository;
import br.com.logistica.logistica.repository.RastreamentoPosicaoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Rastreio público para o destinatário (sem login), acessado por um código aleatório de 128 bits.
 * <p>
 * Decisões de privacidade e segurança (LGPD art. 6º, III — princípio da necessidade):
 * <ul>
 *   <li>não expõe descrição da carga, nomes, placa nem a posição exata do caminhão — a localização do
 *       motorista é dado pessoal dele, e a posição ao vivo de um caminhão carregado é risco de roubo de carga;</li>
 *   <li>mostra só status, previsão, quantas entregas faltam antes e, quando é a próxima parada,
 *       a distância aproximada (arredondada, em linha reta);</li>
 *   <li>o link expira alguns dias após a entrega.</li>
 * </ul>
 * Limitação conhecida: não há limite de requisições por IP. Com códigos de 128 bits a enumeração é inviável,
 * mas em produção um rate limit no proxy seria recomendável.
 */
@RestController
@RequestMapping("/api/publico/rastreio")
public class RastreioPublicoController {
    private final CargaRepository cargas;
    private final ParadaViagemRepository paradas;
    private final RastreamentoPosicaoRepository posicoes;
    private final ComprovanteEntregaRepository comprovantes;
    private final int diasValidadeAposEntrega;

    public RastreioPublicoController(CargaRepository cargas, ParadaViagemRepository paradas, RastreamentoPosicaoRepository posicoes,
                                     ComprovanteEntregaRepository comprovantes,
                                     @Value("${tms.rastreio.dias-apos-entrega:7}") int diasValidadeAposEntrega) {
        this.cargas = cargas;
        this.paradas = paradas;
        this.posicoes = posicoes;
        this.comprovantes = comprovantes;
        this.diasValidadeAposEntrega = diasValidadeAposEntrega;
    }

    public record Rastreio(String etapa, String titulo, String detalhe, String destino, LocalDate prazoEntrega,
                           LocalDateTime previsaoChegada, Integer entregasAntes, Integer distanciaAproximadaKm,
                           LocalDateTime entregueEm, LocalDateTime atualizadoEm) { }

    @GetMapping("/{codigo}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> consultar(@PathVariable String codigo) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9_-]{16,32}")) return naoEncontrado();
        Carga carga = cargas.findByCodigoRastreio(codigo).orElse(null);
        if (carga == null) return naoEncontrado();
        Endereco e = carga.getEnderecoEntrega() != null ? carga.getEnderecoEntrega() : carga.getCliente().getEndereco();
        String destino = e == null ? null : e.getCidade() + "/" + e.getUf();
        LocalDateTime agora = LocalDateTime.now();

        if (carga.getStatus() == StatusCarga.ENTREGUE) {
            LocalDateTime entregueEm = comprovantes.findByCargaId(carga.getId()).map(ComprovanteEntrega::getEntregueEm).orElse(null);
            if (entregueEm != null && entregueEm.isBefore(agora.minusDays(diasValidadeAposEntrega))) {
                return ResponseEntity.status(HttpStatus.GONE).body(Map.of("erro", "Este link de rastreio expirou."));
            }
            return ok(new Rastreio("ENTREGUE", "Entrega realizada", "A entrega foi confirmada no endereço de destino.",
                    destino, carga.getPrazoEntrega(), null, 0, null, entregueEm, agora));
        }
        if (carga.getStatus() == StatusCarga.EM_TRANSITO && carga.getSolicitacao() != null) {
            Long viagemId = carga.getSolicitacao().getId();
            List<ParadaViagem> rota = paradas.findBySolicitacaoIdOrderByOrdemAsc(viagemId);
            ParadaViagem minha = rota.stream().filter(p -> p.getCarga() != null && p.getCarga().getId().equals(carga.getId())).findFirst().orElse(null);
            ParadaViagem proxima = rota.stream().filter(p -> p.getStatus() == StatusParadaViagem.PENDENTE).findFirst().orElse(null);
            int antes = minha == null ? 0 : (int) rota.stream().filter(p -> p.getTipo() == TipoParadaViagem.ENTREGA
                    && p.getStatus() == StatusParadaViagem.PENDENTE && p.getOrdem() < minha.getOrdem()).count();
            Integer distanciaKm = null;
            if (minha != null && proxima != null && minha.getId().equals(proxima.getId())) {
                distanciaKm = posicoes.findFirstBySolicitacaoIdOrderByRecebidaEmDesc(viagemId)
                        .filter(p -> p.getRecebidaEm().isAfter(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(10)))
                        .map(p -> (int) Math.max(1, Math.round(distanciaKm(p, minha))))
                        .orElse(null);
            }
            String detalhe = antes == 0 ? "Sua entrega é a próxima parada do caminhão."
                    : antes == 1 ? "Há 1 entrega antes da sua." : "Há " + antes + " entregas antes da sua.";
            return ok(new Rastreio("EM_ROTA", "A caminho", detalhe, destino, carga.getPrazoEntrega(),
                    minha == null ? null : minha.getPrevisaoChegada(), antes, distanciaKm, null, agora));
        }
        if (carga.getStatus() == StatusCarga.ALOCADA || carga.getStatus() == StatusCarga.CARREGADA) {
            return ok(new Rastreio("PROGRAMADA", "Entrega programada", "Seu pedido já está em uma viagem e será despachado em breve.",
                    destino, carga.getPrazoEntrega(), null, null, null, null, agora));
        }
        return ok(new Rastreio("RECEBIDO", "Pedido recebido", "Estamos organizando a viagem que levará seu pedido.",
                destino, carga.getPrazoEntrega(), null, null, null, null, agora));
    }

    private static ResponseEntity<Rastreio> ok(Rastreio r) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(r);
    }

    private static ResponseEntity<Map<String, String>> naoEncontrado() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", "Código de rastreio não encontrado."));
    }

    /** Distância em linha reta (km) entre a última posição e a parada. */
    private static double distanciaKm(RastreamentoPosicao p, ParadaViagem parada) {
        double r = 6371.0;
        double la1 = Math.toRadians(p.getLatitude().doubleValue()), la2 = Math.toRadians(parada.getLatitude().doubleValue());
        double dLa = la2 - la1, dLo = Math.toRadians(parada.getLongitude().doubleValue() - p.getLongitude().doubleValue());
        double h = Math.sin(dLa / 2) * Math.sin(dLa / 2) + Math.cos(la1) * Math.cos(la2) * Math.sin(dLo / 2) * Math.sin(dLo / 2);
        return 2 * r * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    }
}
