package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.Caminhao;
import br.com.logistica.logistica.model.Carga;
import br.com.logistica.logistica.model.CentroDistribuicao;
import br.com.logistica.logistica.model.Endereco;
import br.com.logistica.logistica.repository.CentroDistribuicaoRepository;
import br.com.logistica.logistica.model.TipoParadaViagem;
import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Roteirização específica para caminhão (peso, altura, largura, comprimento) pela HERE.
 * A API de rotas do Google não oferece modo caminhão com essas restrições, por isso não é usada aqui.
 */
@Service
public class HereRoutingService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HereRoutingService.class);
    private final RestClient http = RestClient.create();
    private final String apiKey;
    private final CentroDistribuicaoRepository centros;
    private final String avoidAreas;
    private final double maxDropLegKm;

    public HereRoutingService(@Value("${here.api-key:}") String apiKey,
                              CentroDistribuicaoRepository centros,
                              @Value("${here.avoid-areas:}") String avoidAreas,
                              @Value("${tms.max-drop-leg-km:50}") double maxDropLegKm) {
        this.apiKey = apiKey;
        this.centros = centros;
        this.avoidAreas = avoidAreas;
        this.maxDropLegKm = maxDropLegKm;
    }

    public RoutePlan plan(Caminhao caminhao, List<Carga> cargas) {
        requireConfiguration();
        // O CD é cadastrado no sistema (Configurações → Centro de distribuição), igual para todos os usuários.
        CentroDistribuicao cd = centros.findFirstByOrderByIdAsc().orElseThrow(() -> new RegraNegocioException(
                "Cadastre o endereço do centro de distribuição em Configurações → Centro de distribuição (somente administrador)."));
        String depotAddress = formatAddress(cd.getEndereco());
        Endereco cdEndereco = cd.getEndereco();
        GeoPoint depot;
        try {
            depot = cdEndereco.getLatitude() != null && cdEndereco.getLongitude() != null
                    ? new GeoPoint(cdEndereco.getLatitude(), cdEndereco.getLongitude()) : geocode(depotAddress);
        } catch (EnderecoImprecisoException e) {
            throw new EnderecoImprecisoException("Endereço do centro de distribuição inválido. " + e.getMessage()
                    + " Corrija em Configurações → Centro de distribuição.");
        }
        List<StopPoint> deliveries = new ArrayList<>();
        for (Carga carga : cargas) {
            Endereco address = carga.getEnderecoEntrega() != null ? carga.getEnderecoEntrega() : carga.getCliente().getEndereco();
            String formatted = formatAddress(address);
            // Reaproveita as coordenadas gravadas no cadastro (geocodificadas ao salvar); só consulta o HERE se faltarem.
            GeoPoint geo = address.getLatitude() != null && address.getLongitude() != null
                    ? new GeoPoint(address.getLatitude(), address.getLongitude()) : geocode(formatted);
            deliveries.add(new StopPoint("carga-" + carga.getId(), carga, TipoParadaViagem.ENTREGA, formatted, geo));
        }

        Map<String, StopPoint> byId = new HashMap<>();
        deliveries.forEach(stop -> byId.put(stop.id(), stop));
        UriComponentsBuilder sequence = UriComponentsBuilder.fromUriString("https://wps.hereapi.com/v8/findsequence2")
                // A HERE exige ids únicos: saída e retorno ao CD precisam de nomes diferentes.
                .queryParam("start", "cd-saida;" + depot.latitude() + "," + depot.longitude())
                .queryParam("end", "cd-retorno;" + depot.latitude() + "," + depot.longitude())
                .queryParam("mode", "fastest;truck;traffic:enabled;dirtRoad:-3")
                .queryParam("departure", horario(OffsetDateTime.now()))
                .queryParam("improveFor", "distance")
                .queryParam("apiKey", apiKey);
        for (int i = 0; i < deliveries.size(); i++) {
            StopPoint point = deliveries.get(i);
            sequence.queryParam("destination" + i, point.id() + ";" + point.geo().latitude() + "," + point.geo().longitude());
        }
        JsonNode sequenceJson = get(sequence.build().encode().toUri(), "HERE não conseguiu ordenar as paradas da viagem.");
        JsonNode orderedWaypoints = sequenceJson.path("results").path(0).path("waypoints");
        if (!orderedWaypoints.isArray() || orderedWaypoints.isEmpty()) {
            throw new RegraNegocioException("Não existe uma sequência de rota válida para as entregas e o retorno ao CD.");
        }

        List<StopPoint> ordered = new ArrayList<>();
        for (JsonNode waypoint : orderedWaypoints) {
            StopPoint stop = byId.get(waypoint.path("id").asText());
            if (stop != null) ordered.add(stop);
        }
        if (ordered.size() != deliveries.size()) throw new RegraNegocioException("O provedor de rotas retornou uma sequência incompleta.");

        List<PlannedStop> result = new ArrayList<>();
        GeoPoint previous = depot;
        double totalKm = 0;
        long totalSeconds = 0;
        int order = 1;
        List<Carga> remainingLoads = new ArrayList<>(cargas);
        OffsetDateTime estimatedDeparture = OffsetDateTime.now();
        for (StopPoint stop : ordered) {
            Leg leg = routeLeg(previous, stop.geo(), caminhao, remainingLoads, estimatedDeparture.plusSeconds(totalSeconds));
            if (leg.distanceMeters().doubleValue() / 1000d > maxDropLegKm && stop.type() == TipoParadaViagem.ENTREGA && !result.isEmpty()) {
                throw new RegraNegocioException("Paradas de entrega consecutivas ficam a mais de " + maxDropLegKm + " km; divida as cargas em viagens diferentes.");
            }
            result.add(new PlannedStop(order++, stop.carga(), stop.type(), stop.address(), stop.geo(), leg));
            totalKm += leg.distanceMeters().doubleValue() / 1000d;
            totalSeconds += leg.durationSeconds();
            previous = stop.geo();
            remainingLoads.removeIf(load -> load.getId().equals(stop.carga().getId()));
        }
        Leg returnLeg = routeLeg(previous, depot, caminhao, remainingLoads, estimatedDeparture.plusSeconds(totalSeconds));
        result.add(new PlannedStop(order, null, TipoParadaViagem.RETORNO_CD, depotAddress, depot, returnLeg));
        totalKm += returnLeg.distanceMeters().doubleValue() / 1000d;
        totalSeconds += returnLeg.durationSeconds();
        return new RoutePlan(List.copyOf(result), BigDecimal.valueOf(totalKm).setScale(2, java.math.RoundingMode.HALF_UP), totalSeconds);
    }

    private Leg routeLeg(GeoPoint origin, GeoPoint destination, Caminhao truck, List<Carga> cargas, OffsetDateTime departure) {
        // Peso real em movimento: tara do veículo + carroceria + cargas ainda a bordo.
        BigDecimal loadedKg = CapacidadeService.pesoBruto(truck, CapacidadeService.pesoTotal(cargas));
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString("https://router.hereapi.com/v8/routes")
                .queryParam("transportMode", "truck")
                .queryParam("routingMode", "fast")
                .queryParam("origin", origin.latitude() + "," + origin.longitude())
                .queryParam("destination", destination.latitude() + "," + destination.longitude())
                .queryParam("departureTime", horario(departure))
                // "notices" não é um valor aceito em return: os avisos já vêm por padrão em cada seção.
                .queryParam("return", "summary,polyline")
                .queryParam("avoid[features]", "uTurns,dirtRoad")
                // Routing v8: pesos em kg inteiros; dimensões em centímetros inteiros.
                .queryParam("vehicle[currentWeight]", inteiro(loadedKg))
                .queryParam("vehicle[grossWeight]", inteiro(truck.getCapacidadePesoKg()))
                .queryParam("apiKey", apiKey);
        // Dimensões EXTERNAS do veículo (para viadutos, túneis, vias estreitas). As medidas internas da carroceria
        // são menores e dariam uma falsa sensação de segurança, então só enviamos se estiverem cadastradas.
        if (truck.getAlturaTotalM() != null) uri.queryParam("vehicle[height]", centimetros(truck.getAlturaTotalM()));
        if (truck.getLarguraTotalM() != null) uri.queryParam("vehicle[width]", centimetros(truck.getLarguraTotalM()));
        if (truck.getComprimentoTotalM() != null) uri.queryParam("vehicle[length]", centimetros(truck.getComprimentoTotalM()));
        if (avoidAreas != null && !avoidAreas.isBlank()) uri.queryParam("avoid[areas]", avoidAreas);
        JsonNode root = get(uri.build().encode().toUri(), "HERE não encontrou um trecho de rota compatível com o caminhão.");
        JsonNode route = root.path("routes").path(0);
        if (route.isMissingNode()) throw new RegraNegocioException("HERE não retornou uma rota para um dos trechos.");
        JsonNode summary = route.path("sections").path(0).path("summary");
        BigDecimal meters = BigDecimal.valueOf(summary.path("length").asLong());
        long seconds = summary.path("duration").asLong(-1);
        if (seconds < 0) throw new RegraNegocioException("HERE retornou uma duração de rota inválida.");
        String polyline = route.path("sections").path(0).path("polyline").asText("");
        // Avisos críticos (ex.: restrição de peso/altura/horário para caminhão) não bloqueiam mais o planejamento:
        // muitas vezes a restrição está no próprio endereço de entrega e só o operador pode decidir
        // (trocar o veículo por um VUC, mudar o horário, combinar com o cliente). Eles viram alertas visíveis.
        List<String> alertas = new ArrayList<>();
        for (JsonNode section : route.path("sections")) {
            for (JsonNode notice : section.path("notices")) {
                if (!"critical".equalsIgnoreCase(notice.path("severity").asText())) continue;
                LOG.warn("Aviso crítico da HERE no trecho {} → {}: {}", origin, destination, notice);
                alertas.add(descreverAviso(notice));
            }
        }
        return new Leg(meters, seconds, polyline, alertas.isEmpty() ? null : String.join(" ", new LinkedHashSet<>(alertas)));
    }

    /** true quando há chave HERE configurada. */
    public boolean configurado() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Geocodificação "de melhor esforço" usada ao salvar cadastros: devolve vazio se o HERE não estiver
     * configurado ou não encontrar o endereço, sem impedir o cadastro. O planejamento volta a validar.
     */
    public Optional<GeoPoint> geocodificar(Endereco endereco) {
        if (!configurado() || endereco == null) return Optional.empty();
        try {
            return Optional.of(geocode(formatAddress(endereco)));
        } catch (EnderecoImprecisoException e) {
            throw e; // endereço errado/vago: o cadastro é recusado para ser corrigido agora, não no planejamento
        } catch (RegraNegocioException e) {
            return Optional.empty(); // HERE fora do ar ou sem internet: salva sem coordenadas, o planejamento tenta de novo
        }
    }

    /** Tipos de resultado da HERE precisos o bastante para uma entrega (descarta cidade, bairro, CEP genérico...). */
    private static final Set<String> TIPOS_PRECISOS = Set.of("houseNumber", "street", "place", "intersection", "addressBlock");
    /** Nota mínima de correspondência (0 a 1) entre o texto pesquisado e o resultado da HERE. */
    private static final double NOTA_MINIMA = 0.7;

    /** Endereço que a HERE não encontrou, ou encontrou só de forma vaga (ex.: apenas a cidade). */
    public static class EnderecoImprecisoException extends RegraNegocioException {
        public EnderecoImprecisoException(String mensagem) { super(mensagem); }
    }

    private static String descreverTipo(String tipo) {
        return switch (tipo) {
            case "locality" -> "apenas a cidade ou o bairro";
            case "administrativeArea" -> "apenas o estado ou o município";
            case "postalCodePoint" -> "apenas o CEP";
            default -> "resultado genérico";
        };
    }

    private GeoPoint geocode(String address) {
        URI uri = UriComponentsBuilder.fromUriString("https://geocode.search.hereapi.com/v1/geocode")
                .queryParam("q", address).queryParam("limit", 1).queryParam("in", "countryCode:BRA")
                .queryParam("apiKey", apiKey).build().encode().toUri();
        JsonNode root = get(uri, "Não foi possível localizar o endereço: " + address);
        JsonNode item = root.path("items").path(0);
        JsonNode position = item.path("position");
        if (item.isMissingNode() || position.isMissingNode()) {
            throw new EnderecoImprecisoException("Endereço não encontrado: \"" + address + "\". Confira rua, número, cidade e UF.");
        }
        String tipo = item.path("resultType").asText("");
        double nota = item.path("scoring").path("queryScore").asDouble(1.0);
        String encontrado = item.path("address").path("label").asText(item.path("title").asText(""));
        if (!TIPOS_PRECISOS.contains(tipo) || nota < NOTA_MINIMA) {
            LOG.warn("Endereço impreciso: pesquisado \"{}\", HERE achou \"{}\" (tipo {}, nota {})", address, encontrado, tipo, nota);
            throw new EnderecoImprecisoException("Endereço não encontrado com precisão: \"" + address + "\". A HERE só localizou \""
                    + encontrado + "\"" + (TIPOS_PRECISOS.contains(tipo) ? "" : " (" + descreverTipo(tipo) + ")") + ". Confira rua, número, cidade e UF.");
        }
        return new GeoPoint(BigDecimal.valueOf(position.path("lat").asDouble()), BigDecimal.valueOf(position.path("lng").asDouble()));
    }

    /** Traduz um aviso crítico da HERE para o operador, usando os detalhes que vierem (peso, altura, horário...). */
    private static String descreverAviso(JsonNode notice) {
        String code = notice.path("code").asText("");
        String base = switch (code) {
            case "violatedVehicleRestriction" -> "Trecho com restrição para este caminhão";
            case "violatedAvoidDirtRoad" -> "Trecho inclui estrada de terra";
            case "violatedAvoidUTurns" -> "Trecho exige retorno (U-turn)";
            case "violatedBlockedRoad" -> "Trecho passa por via bloqueada";
            case "seasonalClosure" -> "Trecho com via fechada sazonalmente";
            default -> notice.path("title").asText("Restrição de veículo");
        };
        List<String> partes = new ArrayList<>();
        for (JsonNode d : notice.path("details")) {
            if (d.hasNonNull("maxGrossWeight")) partes.add("peso máx. " + d.path("maxGrossWeight").asLong() / 1000 + " t");
            if (d.hasNonNull("maxWeight")) partes.add("peso máx. " + d.path("maxWeight").path("value").asLong(d.path("maxWeight").asLong()) / 1000 + " t");
            if (d.hasNonNull("maxHeight")) partes.add("altura máx. " + d.path("maxHeight").asLong() / 100.0 + " m");
            if (d.hasNonNull("maxWidth")) partes.add("largura máx. " + d.path("maxWidth").asLong() / 100.0 + " m");
            if (d.hasNonNull("maxLength")) partes.add("comprimento máx. " + d.path("maxLength").asLong() / 100.0 + " m");
            if (d.path("timeDependent").asBoolean(false) || d.hasNonNull("restrictedTimes")) partes.add("restrição por horário");
            if (partes.isEmpty() && d.hasNonNull("cause")) partes.add(d.path("cause").asText());
        }
        return base + (partes.isEmpty() ? "." : " (" + String.join(", ", new LinkedHashSet<>(partes)) + ").");
    }

    private static String inteiro(BigDecimal valor) {
        return valor.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String centimetros(BigDecimal metros) {
        return metros.multiply(BigDecimal.valueOf(100)).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    /** ISO-8601 sem frações de segundo (ex.: 2026-11-14T00:40:01-03:00): o serviço de sequência da HERE não aceita nanossegundos. */
    private static String horario(OffsetDateTime t) {
        return t.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private JsonNode get(URI uri, String error) {
        try {
            return http.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (org.springframework.web.client.RestClientResponseException e) {
            // Mostra o motivo devolvido pela HERE. A URL não é registrada porque contém a chave (apiKey).
            String detalhe = motivoHere(e.getResponseBodyAsString());
            LOG.warn("HERE respondeu {} em {}: {}", e.getStatusCode().value(), uri.getHost() + uri.getPath(), e.getResponseBodyAsString());
            String dica = switch (e.getStatusCode().value()) {
                case 401 -> " A chave HERE é inválida.";
                case 403 -> " A chave HERE não tem acesso a este serviço no seu plano.";
                case 429 -> " A cota da HERE foi excedida.";
                default -> "";
            };
            throw new RegraNegocioException(error + dica + (detalhe.isBlank() ? "" : " Detalhe da HERE: " + detalhe));
        } catch (RuntimeException e) {
            LOG.warn("Falha ao chamar a HERE em {}: {}", uri.getHost() + uri.getPath(), e.toString());
            throw new RegraNegocioException(error + " Não foi possível conectar à HERE; verifique a internet.");
        }
    }

    /** Extrai a mensagem de erro dos formatos de resposta da HERE ("errors", "title", "cause"). */
    private static String motivoHere(String corpo) {
        if (corpo == null || corpo.isBlank()) return "";
        try {
            JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(corpo);
            if (n.path("errors").isArray() && !n.path("errors").isEmpty()) return n.path("errors").get(0).asText();
            if (n.hasNonNull("title")) return n.path("title").asText() + (n.hasNonNull("cause") ? " (" + n.path("cause").asText() + ")" : "");
        } catch (RuntimeException ignored) { /* corpo não é JSON */ }
        return corpo.length() > 200 ? corpo.substring(0, 200) : corpo;
    }

    private void requireConfiguration() {
        if (apiKey == null || apiKey.isBlank()) throw new RegraNegocioException("Configure a chave HERE (here.api-key) para calcular rotas.");
    }

    private String formatAddress(Endereco e) {
        if (e == null) throw new RegraNegocioException("A carga precisa de um endereço de entrega ou de um cliente com endereço cadastrado.");
        String result = String.join(", ", Arrays.asList(e.getLogradouro(), e.getNumero(), e.getComplemento(), e.getBairro(), e.getCidade(), e.getUf(), e.getCep()).stream().filter(v -> v != null && !v.isBlank()).toList());
        if (result.isBlank()) throw new RegraNegocioException("Endereço de entrega incompleto.");
        return result + ", Brasil";
    }

    public record GeoPoint(BigDecimal latitude, BigDecimal longitude) { }
    /** alerta: restrições para o veículo apontadas pela HERE neste trecho (null se não houver). */
    public record Leg(BigDecimal distanceMeters, long durationSeconds, String polyline, String alerta) { }
    public record PlannedStop(int order, Carga carga, TipoParadaViagem type, String address, GeoPoint geo, Leg incomingLeg) { }
    public record RoutePlan(List<PlannedStop> stops, BigDecimal distanceKm, long durationSeconds) { }
    private record StopPoint(String id, Carga carga, TipoParadaViagem type, String address, GeoPoint geo) { }
}
