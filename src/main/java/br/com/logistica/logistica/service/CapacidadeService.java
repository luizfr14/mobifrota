package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.Caminhao;
import br.com.logistica.logistica.model.Carga;
import br.com.logistica.logistica.model.Carroceria;
import br.com.logistica.logistica.model.TipoCarroceria;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Regras de compatibilidade e capacidade entre um caminhão e um conjunto de cargas.
 * Usada no planejamento, na busca de caminhões compatíveis e na sugestão automática de viagens.
 */
@Service
public class CapacidadeService {

    /** Lança {@link RegraNegocioException} com o motivo quando o conjunto não cabe no caminhão. */
    public void validar(Caminhao caminhao, List<Carga> cargas) {
        Carroceria carroceria = caminhao.getCarroceria();
        exigir(carroceria != null, "Caminhão sem carroceria.");
        BigDecimal peso = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        for (Carga c : cargas) {
            peso = peso.add(c.getPesoTotalKg());
            volume = volume.add(c.getVolumeTotalM3());
            Set<TipoCarroceria> tipos = c.getTipoCarga().getCarroceriasCompativeis();
            if (!tipos.isEmpty() && !tipos.contains(carroceria.getTipoCarroceria())) {
                throw new RegraNegocioException("A carroceria " + nome(carroceria) + " não é compatível com a carga \"" + c.getDescricao() + "\".");
            }
            if (!c.getTipoCarga().isPermiteCompartilhamento() && cargas.size() > 1) {
                throw new RegraNegocioException("A carga \"" + c.getDescricao() + "\" é de um tipo que precisa viajar sozinha.");
            }
        }
        BigDecimal pesoCarroceria = carroceria.getPesoProprioKg();
        exigir(pesoCarroceria != null && pesoCarroceria.signum() >= 0, "Informe o peso próprio da carroceria antes de planejar a viagem.");
        exigir(caminhao.getTaraKg() != null, "Informe a tara do caminhão " + caminhao.getPlaca() + " no cadastro antes de planejar a viagem.");
        // A rota de caminhão (HERE) depende das medidas externas: sem elas, viadutos e túneis baixos não seriam evitados.
        exigir(caminhao.getAlturaTotalM() != null && caminhao.getLarguraTotalM() != null && caminhao.getComprimentoTotalM() != null,
                "Informe altura, largura e comprimento totais do caminhão " + caminhao.getPlaca() + " no cadastro antes de planejar a viagem.");
        exigir(peso.compareTo(carroceria.getCapacidadePesoKg()) <= 0, "O peso das cargas excede a capacidade útil da carroceria.");
        // PBT = tara do veículo + carroceria + carga (Lei da Balança).
        exigir(pesoBruto(caminhao, peso).compareTo(caminhao.getCapacidadePesoKg()) <= 0,
                "Tara + carroceria + cargas ultrapassam o PBT do caminhão " + caminhao.getPlaca() + ".");
        exigir(volume.compareTo(volumeCarroceria(carroceria)) <= 0, "O volume das cargas excede o espaço da carroceria.");
    }

    public boolean cabe(Caminhao caminhao, List<Carga> cargas) {
        try {
            validar(caminhao, cargas);
            return true;
        } catch (RegraNegocioException e) {
            return false;
        }
    }

    /** Peso em movimento: tara + carroceria + carga. */
    public static BigDecimal pesoBruto(Caminhao caminhao, BigDecimal pesoCargas) {
        BigDecimal tara = Optional.ofNullable(caminhao.getTaraKg()).orElse(BigDecimal.ZERO);
        BigDecimal carroceria = caminhao.getCarroceria() == null ? BigDecimal.ZERO
                : Optional.ofNullable(caminhao.getCarroceria().getPesoProprioKg()).orElse(BigDecimal.ZERO);
        return tara.add(carroceria).add(pesoCargas);
    }

    public static BigDecimal volumeCarroceria(Carroceria c) {
        if (c == null || c.getComprimentoCarroceria() == null || c.getLarguraCarroceria() == null || c.getAlturaCarroceria() == null) return BigDecimal.ZERO;
        return c.getComprimentoCarroceria().multiply(c.getLarguraCarroceria()).multiply(c.getAlturaCarroceria());
    }

    public static BigDecimal pesoTotal(List<Carga> cargas) {
        return cargas.stream().map(Carga::getPesoTotalKg).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal volumeTotal(List<Carga> cargas) {
        return cargas.stream().map(Carga::getVolumeTotalM3).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String nome(Carroceria c) {
        return c.getTipoCarroceria() == null ? "" : c.getTipoCarroceria().getNome();
    }

    private static void exigir(boolean ok, String mensagem) {
        if (!ok) throw new RegraNegocioException(mensagem);
    }
}
