package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.ParadaViagem;
import br.com.logistica.logistica.model.StatusParadaViagem;
import br.com.logistica.logistica.model.TipoParadaViagem;
import br.com.logistica.logistica.repository.ParadaViagemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Previsão de chegada (ETA) das paradas pendentes.
 * <p>
 * Antes, a previsão era calculada uma única vez no planejamento, a partir do horário em que a rota era
 * montada — se o caminhão saísse horas depois, todas as previsões ficavam erradas. Agora ela é
 * recalculada no planejamento, no despacho (saída real) e a cada entrega confirmada:
 * previsão = início + duração dos trechos (HERE, com trânsito previsto) + tempo de descarga por parada.
 * <p>
 * Limitação conhecida: não considera as pausas obrigatórias da Lei 13.103/2015 (descanso do motorista),
 * então viagens longas tendem a ter previsão otimista.
 */
@Service
public class PrevisaoChegadaService {
    private final ParadaViagemRepository paradas;
    private final long tempoParadaSegundos;

    public PrevisaoChegadaService(ParadaViagemRepository paradas,
                                  @Value("${tms.tempo-parada-minutos:15}") long tempoParadaMinutos) {
        this.paradas = paradas;
        this.tempoParadaSegundos = tempoParadaMinutos * 60;
    }

    /** Recalcula as paradas pendentes da viagem considerando que o caminhão parte agora (ou em {@code inicio}). */
    public void recalcular(Long viagemId, LocalDateTime inicio) {
        recalcular(paradas.findBySolicitacaoIdOrderByOrdemAsc(viagemId), inicio);
    }

    public void recalcular(List<ParadaViagem> rota, LocalDateTime inicio) {
        LocalDateTime t = inicio;
        for (ParadaViagem p : rota) {
            if (p.getStatus() != StatusParadaViagem.PENDENTE) continue;
            t = t.plusSeconds(p.getDuracaoTrechoSegundos() == null ? 0 : p.getDuracaoTrechoSegundos());
            p.setPrevisaoChegada(t);
            if (p.getTipo() == TipoParadaViagem.ENTREGA) t = t.plusSeconds(tempoParadaSegundos);
            paradas.save(p);
        }
    }
}
