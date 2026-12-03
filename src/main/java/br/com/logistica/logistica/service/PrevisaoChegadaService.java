package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.Cliente;
import br.com.logistica.logistica.model.ParadaViagem;
import br.com.logistica.logistica.model.StatusParadaViagem;
import br.com.logistica.logistica.model.TipoParadaViagem;
import br.com.logistica.logistica.repository.ParadaViagemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Previsão de chegada (ETA) das paradas pendentes.
 * <p>
 * Recalculada no planejamento, no despacho (saída real) e a cada entrega confirmada:
 * previsão = início + duração dos trechos (HERE, com trânsito previsto) + tempo de descarga por parada.
 * <p>
 * Horário de recebimento do cliente: se o caminhão chega fora da janela, a previsão da entrega passa a ser a
 * abertura (no mesmo dia, se chegou cedo; no dia seguinte, se chegou depois do fechamento) e a parada recebe um
 * aviso com a espera. As paradas seguintes e o retorno ao CD partem desse novo horário. A espera não bloqueia o
 * despacho (o motorista decide onde parar); o prazo da carga continua sendo conferido no planejamento já com ela.
 * <p>
 * Limitação conhecida: não considera as pausas obrigatórias da Lei 13.103/2015 (descanso do motorista),
 * então viagens longas tendem a ter previsão otimista.
 */
@Service
public class PrevisaoChegadaService {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");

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
            LocalDateTime chegada = t.plusSeconds(p.getDuracaoTrechoSegundos() == null ? 0 : p.getDuracaoTrechoSegundos());
            LocalDateTime atendimento = chegada;
            String aviso = null;
            if (p.getTipo() == TipoParadaViagem.ENTREGA && p.getCarga() != null && p.getCarga().getCliente() != null) {
                Cliente cliente = p.getCarga().getCliente();
                atendimento = inicioAtendimento(chegada, cliente.getHorarioAbertura(), cliente.getHorarioFechamento());
                if (atendimento.isAfter(chegada)) {
                    aviso = avisoEspera(chegada, atendimento, cliente.getHorarioAbertura(), cliente.getHorarioFechamento());
                }
            }
            p.setPrevisaoChegada(atendimento);
            p.setAvisoHorario(aviso);
            t = atendimento;
            if (p.getTipo() == TipoParadaViagem.ENTREGA) t = t.plusSeconds(tempoParadaSegundos);
            paradas.save(p);
        }
    }

    /**
     * Quando a entrega pode começar: a própria chegada, se estiver dentro da janela; a abertura do mesmo dia, se
     * chegou antes; a abertura do dia seguinte, se chegou depois do fechamento. Sem janela válida: a chegada.
     */
    static LocalDateTime inicioAtendimento(LocalDateTime chegada, LocalTime abre, LocalTime fecha) {
        if (abre == null || fecha == null || !abre.isBefore(fecha)) return chegada;
        LocalTime hora = chegada.toLocalTime();
        if (hora.isBefore(abre)) return chegada.toLocalDate().atTime(abre);
        if (hora.isAfter(fecha)) return chegada.toLocalDate().plusDays(1).atTime(abre);
        return chegada;
    }

    private static String avisoEspera(LocalDateTime chegada, LocalDateTime atendimento, LocalTime abre, LocalTime fecha) {
        long minutos = Duration.between(chegada, atendimento).toMinutes();
        String espera = minutos >= 60 ? (minutos / 60) + "h" + String.format("%02d", minutos % 60) : minutos + " min";
        return "Chegada prevista " + chegada.format(DIA_HORA) + ", fora do horário do cliente (" + abre.format(HORA) + " às "
                + fecha.format(HORA) + "). Espera de " + espera + " até a abertura; entrega prevista " + atendimento.format(DIA_HORA) + ".";
    }
}
