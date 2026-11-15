package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.repository.CargaRepository;
import br.com.logistica.logistica.repository.ComprovanteEntregaRepository;
import br.com.logistica.logistica.repository.RastreamentoPosicaoRepository;
import br.com.logistica.logistica.repository.SolicitacaoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Indicadores operacionais de um período.
 * <ul>
 *   <li><b>Entregas no prazo</b>: entregas confirmadas até a data-limite da carga. Não é OTIF: o sistema não
 *       registra conferência de quantidade na entrega ("in full"), então só a pontualidade é medida.</li>
 *   <li><b>Ocupação</b>: peso e volume das cargas sobre a capacidade útil da carroceria, nas viagens despachadas.</li>
 *   <li><b>Distância</b>: planejada (rota HERE) e rastreada (soma dos trechos entre posições GPS), quando houver.</li>
 *   <li><b>CO₂</b>: estimativa tanque-à-roda = km ÷ consumo (km/l) × fator de emissão (kg CO₂/l).
 *       Premissas configuráveis e devolvidas na resposta; não substitui um inventário de emissões.</li>
 * </ul>
 */
@Service
public class IndicadoresService {
    private final ComprovanteEntregaRepository comprovantes;
    private final SolicitacaoRepository viagens;
    private final CargaRepository cargas;
    private final RastreamentoPosicaoRepository posicoes;
    private final double consumoPadraoKmL;
    private final double fatorKgCo2PorLitro;

    public IndicadoresService(ComprovanteEntregaRepository comprovantes, SolicitacaoRepository viagens, CargaRepository cargas,
                              RastreamentoPosicaoRepository posicoes,
                              @Value("${tms.co2.consumo-padrao-km-l:3.5}") double consumoPadraoKmL,
                              @Value("${tms.co2.fator-kg-por-litro:2.68}") double fatorKgCo2PorLitro) {
        this.comprovantes = comprovantes;
        this.viagens = viagens;
        this.cargas = cargas;
        this.posicoes = posicoes;
        this.consumoPadraoKmL = consumoPadraoKmL;
        this.fatorKgCo2PorLitro = fatorKgCo2PorLitro;
    }

    public record Dia(LocalDate data, int noPrazo, int atrasadas, int semPrazo) { }

    public record Premissas(double consumoPadraoKmL, double fatorKgCo2PorLitro, int caminhoesSemConsumoInformado, String observacao) { }

    public record Indicadores(int dias, LocalDateTime desde,
                              int entregas, int entregasComPrazo, int entregasNoPrazo, Double percentualNoPrazo, Double atrasoMedioDias,
                              int viagensDespachadas, int viagensConcluidas,
                              Double ocupacaoPesoMediaPct, Double ocupacaoVolumeMediaPct,
                              double kmPlanejados, Double kmRastreados, Double kmPorEntrega,
                              double co2Kg, Double co2KgPorEntrega, Premissas premissas, List<Dia> serieDiaria) { }

    @Transactional(readOnly = true)
    public Indicadores calcular(int dias) {
        LocalDate hoje = LocalDate.now();
        LocalDateTime desde = hoje.minusDays(dias - 1L).atStartOfDay();

        // Pontualidade
        List<ComprovanteEntrega> entregas = comprovantes.findByEntregueEmGreaterThanEqualOrderByEntregueEmAsc(desde);
        int comPrazo = 0, noPrazo = 0;
        long somaAtraso = 0;
        int atrasadas = 0;
        Map<LocalDate, int[]> porDia = new TreeMap<>();
        for (int i = 0; i < Math.min(dias, 31); i++) porDia.put(hoje.minusDays(i), new int[3]);
        for (ComprovanteEntrega c : entregas) {
            LocalDate dia = c.getEntregueEm().toLocalDate();
            LocalDate prazo = c.getCarga().getPrazoEntrega();
            int[] contador = porDia.get(dia);
            if (prazo == null) {
                if (contador != null) contador[2]++;
                continue;
            }
            comPrazo++;
            if (!dia.isAfter(prazo)) {
                noPrazo++;
                if (contador != null) contador[0]++;
            } else {
                atrasadas++;
                somaAtraso += ChronoUnit.DAYS.between(prazo, dia);
                if (contador != null) contador[1]++;
            }
        }

        // Ocupação das viagens despachadas no período
        List<Solicitacao> despachadas = viagens.findByDespachadaEmGreaterThanEqual(desde);
        double somaPeso = 0, somaVolume = 0;
        int comCapacidade = 0;
        for (Solicitacao v : despachadas) {
            if (v.getCaminhao() == null || v.getCaminhao().getCarroceria() == null) continue;
            List<Carga> cs = cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(v.getId());
            Carroceria car = v.getCaminhao().getCarroceria();
            double capPeso = car.getCapacidadePesoKg().doubleValue();
            double capVol = CapacidadeService.volumeCarroceria(car).doubleValue();
            if (capPeso <= 0 || capVol <= 0) continue;
            somaPeso += CapacidadeService.pesoTotal(cs).doubleValue() / capPeso * 100;
            somaVolume += CapacidadeService.volumeTotal(cs).doubleValue() / capVol * 100;
            comCapacidade++;
        }

        // Distância e CO₂ das viagens concluídas no período
        // Só viagens concluídas normalmente; encerradas (interrompidas) distorceriam km e CO₂ por entrega.
        List<Solicitacao> concluidas = viagens.findByConcluidaEmGreaterThanEqual(desde).stream()
                .filter(v -> v.getStatus() == br.com.logistica.logistica.model.enums.StatusSolicitacao.CONCLUIDA).toList();
        double kmPlanejados = 0, kmRastreados = 0, co2 = 0;
        boolean algumRastreio = false;
        int entregasConcluidas = 0;
        Set<Long> semConsumo = new HashSet<>();
        for (Solicitacao v : concluidas) {
            double planejado = v.getDistanciaKm() == null ? 0 : v.getDistanciaKm().doubleValue();
            double rastreado = kmRastreados(v.getId());
            kmPlanejados += planejado;
            if (rastreado > 0) {
                kmRastreados += rastreado;
                algumRastreio = true;
            }
            double km = rastreado > 0 ? rastreado : planejado;
            Caminhao t = v.getCaminhao();
            double consumo = consumoPadraoKmL;
            if (t != null && t.getConsumoKmPorLitro() != null && t.getConsumoKmPorLitro().signum() > 0) consumo = t.getConsumoKmPorLitro().doubleValue();
            else if (t != null) semConsumo.add(t.getId());
            co2 += km / consumo * fatorKgCo2PorLitro;
            entregasConcluidas += cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(v.getId()).size();
        }
        double kmBase = algumRastreio ? kmRastreados : kmPlanejados;

        List<Dia> serie = porDia.entrySet().stream().map(e -> new Dia(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2])).toList();
        return new Indicadores(dias, desde, entregas.size(), comPrazo, noPrazo,
                comPrazo == 0 ? null : arred(noPrazo * 100.0 / comPrazo),
                atrasadas == 0 ? null : arred((double) somaAtraso / atrasadas),
                despachadas.size(), concluidas.size(),
                comCapacidade == 0 ? null : arred(somaPeso / comCapacidade),
                comCapacidade == 0 ? null : arred(somaVolume / comCapacidade),
                arred(kmPlanejados), algumRastreio ? arred(kmRastreados) : null,
                entregasConcluidas == 0 ? null : arred(kmBase / entregasConcluidas),
                arred(co2), entregasConcluidas == 0 ? null : arred(co2 / entregasConcluidas),
                new Premissas(consumoPadraoKmL, fatorKgCo2PorLitro, semConsumo.size(),
                        "Estimativa tanque-à-roda. Fator padrão 2,68 kg CO₂/l = diesel fóssil (IPCC 2006); "
                                + "com a mistura obrigatória de biodiesel a parcela fóssil é menor. Ajuste em tms.co2.*."),
                serie);
    }

    /** Soma dos trechos entre posições consecutivas (ignora saltos impossíveis, > 150 km/h, típicos de GPS ruim). */
    private double kmRastreados(Long viagemId) {
        List<RastreamentoPosicao> ps = posicoes.findBySolicitacaoIdOrderByRecebidaEmAsc(viagemId);
        double total = 0;
        for (int i = 1; i < ps.size(); i++) {
            RastreamentoPosicao a = ps.get(i - 1), b = ps.get(i);
            double km = SugestaoViagemService.haversineKm(
                    new double[]{a.getLatitude().doubleValue(), a.getLongitude().doubleValue()},
                    new double[]{b.getLatitude().doubleValue(), b.getLongitude().doubleValue()});
            double horas = Math.max(1, ChronoUnit.SECONDS.between(a.getCapturadaEm(), b.getCapturadaEm())) / 3600.0;
            if (km / horas <= 150) total += km;
        }
        return total;
    }

    private static double arred(double v) {
        return BigDecimal.valueOf(v).setScale(1, java.math.RoundingMode.HALF_UP).doubleValue();
    }
}
