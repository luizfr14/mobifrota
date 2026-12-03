package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.Caminhao;
import br.com.logistica.logistica.model.Carga;
import br.com.logistica.logistica.model.Endereco;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.repository.CaminhaoRepository;
import br.com.logistica.logistica.repository.CargaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;

/**
 * Sugestão automática de viagens (consolidação de cargas fracionadas).
 * <p>
 * Heurística gulosa, não ótima (o problema completo é uma variação do problema de roteamento de
 * veículos com capacidade — NP-difícil):
 * <ol>
 *   <li>ordena as cargas pendentes pelo prazo (as sem prazo vão por último) e, no empate, pela mais pesada;</li>
 *   <li>a carga mais urgente ainda livre vira a "semente" de uma viagem;</li>
 *   <li>candidatas = cargas livres próximas da semente (raio em linha reta quando há coordenadas;
 *       mesma cidade/UF quando não há), da mais próxima para a mais distante;</li>
 *   <li>para cada caminhão livre, adiciona candidatas enquanto couberem ({@link CapacidadeService});</li>
 *   <li>escolhe o caminhão que leva mais cargas; no empate, o de maior aproveitamento (menos espaço ocioso);</li>
 *   <li>repete até acabarem cargas ou caminhões. Cargas que sobram voltam com o motivo.</li>
 * </ol>
 * A sugestão não reserva nada: a validação definitiva (rota real, distância entre paradas, prazos)
 * acontece quando a viagem é planejada.
 */
@Service
public class SugestaoViagemService {
    private final CargaRepository cargas;
    private final CaminhaoRepository caminhoes;
    private final CapacidadeService capacidade;
    private final double raioKm;

    public SugestaoViagemService(CargaRepository cargas, CaminhaoRepository caminhoes, CapacidadeService capacidade,
                                 @Value("${tms.sugestao.raio-km:${tms.max-drop-leg-km:50}}") double raioKm) {
        this.cargas = cargas;
        this.caminhoes = caminhoes;
        this.capacidade = capacidade;
        this.raioKm = raioKm;
    }

    public record Sugestao(Long caminhaoId, String placa, String carroceria, List<Long> cargaIds, List<String> cargas,
                           String regiao, BigDecimal pesoKg, BigDecimal volumeM3, int ocupacaoPesoPct, int ocupacaoVolumePct,
                           LocalDate prazoMaisProximo, boolean contemCargaAtrasada) { }

    public record CargaNaoAlocada(Long cargaId, String descricao, String motivo) { }

    public record Resultado(List<Sugestao> sugestoes, List<CargaNaoAlocada> naoAlocadas, String criterioProximidade, double raioKm) { }

    @Transactional(readOnly = true)
    public Resultado sugerir() {
        List<Carga> livres = new ArrayList<>(cargas.findByStatusAndSolicitacaoIsNull(StatusCarga.PENDENTE));
        livres.sort(Comparator.comparing(Carga::getPrazoEntrega, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Carga::getPesoTotalKg, Comparator.reverseOrder()));
        List<Caminhao> frota = caminhoes.findAll().stream().filter(Caminhao::isAtivo).toList();
        List<Caminhao> disponiveis = new ArrayList<>(frota.stream().filter(t -> t.getStatus() == StatusCaminhao.DISPONIVEL).toList());
        boolean todasComCoordenadas = !livres.isEmpty() && livres.stream().allMatch(c -> coordenadas(c) != null);

        List<Sugestao> sugestoes = new ArrayList<>();
        List<CargaNaoAlocada> naoAlocadas = new ArrayList<>();
        LocalDate hoje = LocalDate.now();

        while (!livres.isEmpty()) {
            Carga semente = livres.get(0);
            if (disponiveis.isEmpty()) {
                livres.forEach(c -> naoAlocadas.add(new CargaNaoAlocada(c.getId(), c.getDescricao(), "Não sobrou caminhão disponível nesta rodada.")));
                break;
            }
            List<Carga> candidatas = livres.stream().filter(c -> c != semente && proximas(semente, c))
                    .sorted(Comparator.comparingDouble(c -> distanciaOuZero(semente, c))).toList();

            Caminhao melhorCaminhao = null;
            List<Carga> melhorGrupo = List.of();
            double melhorPontuacao = -1;
            for (Caminhao t : disponiveis) {
                if (!capacidade.cabe(t, List.of(semente))) continue;
                List<Carga> grupo = new ArrayList<>(List.of(semente));
                for (Carga c : candidatas) {
                    grupo.add(c);
                    if (!capacidade.cabe(t, grupo)) grupo.remove(grupo.size() - 1);
                }
                double pontuacao = grupo.size() * 1000 + Math.max(ocupacaoPeso(t, grupo), ocupacaoVolume(t, grupo));
                if (pontuacao > melhorPontuacao) {
                    melhorPontuacao = pontuacao;
                    melhorCaminhao = t;
                    melhorGrupo = grupo;
                }
            }

            if (melhorCaminhao == null) {
                boolean algumaFrotaComporta = frota.stream().anyMatch(t -> capacidade.cabe(t, List.of(semente)));
                naoAlocadas.add(new CargaNaoAlocada(semente.getId(), semente.getDescricao(), algumaFrotaComporta
                        ? "Os caminhões que comportam esta carga estão ocupados ou já foram usados nesta rodada."
                        : motivoIncompatibilidade(frota, semente)));
                livres.remove(0);
                continue;
            }

            List<Carga> grupo = melhorGrupo;
            LocalDate prazo = grupo.stream().map(Carga::getPrazoEntrega).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
            sugestoes.add(new Sugestao(melhorCaminhao.getId(), melhorCaminhao.getPlaca(),
                    melhorCaminhao.getCarroceria().getTipoCarroceria() == null ? null : melhorCaminhao.getCarroceria().getTipoCarroceria().getNome(),
                    grupo.stream().map(Carga::getId).toList(), grupo.stream().map(Carga::getDescricao).toList(),
                    regiao(grupo), CapacidadeService.pesoTotal(grupo), CapacidadeService.volumeTotal(grupo).setScale(2, RoundingMode.HALF_UP),
                    (int) Math.round(ocupacaoPeso(melhorCaminhao, grupo)), (int) Math.round(ocupacaoVolume(melhorCaminhao, grupo)),
                    prazo, prazo != null && prazo.isBefore(hoje)));
            livres.removeAll(grupo);
            disponiveis.remove(melhorCaminhao);
        }
        return new Resultado(sugestoes, naoAlocadas,
                livres.isEmpty() && sugestoes.isEmpty() && naoAlocadas.isEmpty() ? "nenhuma carga pendente"
                        : todasComCoordenadas ? "distância em linha reta de até " + (int) raioKm + " km"
                        : "mesma cidade (alguns endereços estão sem coordenadas; salve o cadastro de novo com a chave HERE ativa)",
                raioKm);
    }

    private String motivoIncompatibilidade(List<Caminhao> frota, Carga c) {
        if (frota.isEmpty()) return "Não há caminhões ativos cadastrados.";
        try {
            capacidade.validar(frota.get(0), List.of(c));
        } catch (RegraNegocioException e) {
            if (frota.size() == 1) return e.getMessage();
        }
        return "Nenhum caminhão da frota comporta esta carga (carroceria, peso, volume, ou tara/medidas do caminhão não informadas).";
    }

    private boolean proximas(Carga a, Carga b) {
        double[] pa = coordenadas(a), pb = coordenadas(b);
        if (pa != null && pb != null) return haversineKm(pa, pb) <= raioKm;
        return Objects.equals(chaveCidade(a), chaveCidade(b));
    }

    private double distanciaOuZero(Carga a, Carga b) {
        double[] pa = coordenadas(a), pb = coordenadas(b);
        return pa != null && pb != null ? haversineKm(pa, pb) : 0;
    }

    private static Endereco endereco(Carga c) {
        return c.getEnderecoEntrega() != null ? c.getEnderecoEntrega() : c.getCliente().getEndereco();
    }

    private static double[] coordenadas(Carga c) {
        Endereco e = endereco(c);
        if (e == null || e.getLatitude() == null || e.getLongitude() == null) return null;
        return new double[]{e.getLatitude().doubleValue(), e.getLongitude().doubleValue()};
    }

    private static String chaveCidade(Carga c) {
        Endereco e = endereco(c);
        if (e == null || e.getCidade() == null) return null;
        String semAcento = Normalizer.normalize(e.getCidade().trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento + "/" + (e.getUf() == null ? "" : e.getUf().toUpperCase(Locale.ROOT));
    }

    private static String regiao(List<Carga> grupo) {
        LinkedHashSet<String> cidades = new LinkedHashSet<>();
        for (Carga c : grupo) {
            Endereco e = endereco(c);
            if (e != null) cidades.add(e.getCidade() + "/" + e.getUf());
        }
        return String.join(", ", cidades);
    }

    private static double ocupacaoPeso(Caminhao t, List<Carga> grupo) {
        BigDecimal cap = t.getCarroceria().getCapacidadePesoKg();
        return cap == null || cap.signum() == 0 ? 0 : CapacidadeService.pesoTotal(grupo).doubleValue() * 100 / cap.doubleValue();
    }

    private static double ocupacaoVolume(Caminhao t, List<Carga> grupo) {
        BigDecimal cap = CapacidadeService.volumeCarroceria(t.getCarroceria());
        return cap.signum() == 0 ? 0 : CapacidadeService.volumeTotal(grupo).doubleValue() * 100 / cap.doubleValue();
    }

    static double haversineKm(double[] a, double[] b) {
        double r = 6371.0;
        double dLat = Math.toRadians(b[0] - a[0]), dLon = Math.toRadians(b[1] - a[1]);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a[0])) * Math.cos(Math.toRadians(b[0])) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    }
}
