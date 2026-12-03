package br.com.logistica.logistica;

import br.com.logistica.logistica.controller.dto.ComprovanteEntregaResponse;
import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.repository.CaminhaoRepository;
import br.com.logistica.logistica.repository.CargaRepository;
import br.com.logistica.logistica.service.CapacidadeService;
import br.com.logistica.logistica.service.ImagemDataUrl;
import br.com.logistica.logistica.service.RegraNegocioException;
import br.com.logistica.logistica.service.SugestaoViagemService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Regras introduzidas na revisão: PBT com tara, sugestão de viagens, validação de imagem e máscara de documento. */
class RegrasNovasTests {
    private static final AtomicLong IDS = new AtomicLong(1);
    private final CapacidadeService capacidade = new CapacidadeService();

    @Test
    void pbtConsideraTaraDoCaminhao() {
        // carroceria aguenta 8 t; PBT 16 t; carroceria pesa 2 t; carga de 7 t.
        Caminhao t = caminhao(new BigDecimal("16000"), new BigDecimal("6000"));
        List<Carga> sete = List.of(carga("Sete toneladas", 7000, "Campinas"));
        // tara 6 t + carroceria 2 t + carga 7 t = 15 t: cabe
        assertTrue(capacidade.cabe(t, sete));
        // com tara 8 t: 8 + 2 + 7 = 17 t > PBT 16 t — antes da correção isso era aceito (só somava carroceria + carga)
        t.setTaraKg(new BigDecimal("8000"));
        RegraNegocioException e = assertThrows(RegraNegocioException.class, () -> capacidade.validar(t, sete));
        assertTrue(e.getMessage().contains("PBT"));
    }

    @Test
    void semTaraInformadaNaoPlaneja() {
        Caminhao t = caminhao(new BigDecimal("16000"), null);
        assertThrows(RegraNegocioException.class, () -> capacidade.validar(t, List.of(carga("Leve", 100, "Campinas"))));
        // Mesma regra para as medidas externas, que a rota de caminhão (HERE) usa.
        Caminhao semAltura = caminhao(new BigDecimal("16000"), new BigDecimal("6000"));
        semAltura.setAlturaTotalM(null);
        RegraNegocioException e = assertThrows(RegraNegocioException.class, () -> capacidade.validar(semAltura, List.of(carga("Leve", 100, "Campinas"))));
        assertTrue(e.getMessage().contains("altura"));
    }

    @Test
    void sugestaoAgrupaMesmaCidadeESeparaOutraCidade() {
        Carga a = carga("A", 1000, "Campinas"), b = carga("B", 1000, "Campinas"), c = carga("C", 1000, "Santos");
        Caminhao t1 = caminhao(new BigDecimal("16000"), new BigDecimal("6000"));
        Caminhao t2 = caminhao(new BigDecimal("16000"), new BigDecimal("6000"));
        CargaRepository cargas = mock(CargaRepository.class);
        CaminhaoRepository caminhoes = mock(CaminhaoRepository.class);
        when(cargas.findByStatusAndSolicitacaoIsNull(StatusCarga.PENDENTE)).thenReturn(List.of(a, b, c));
        when(caminhoes.findAll()).thenReturn(List.of(t1, t2));

        var resultado = new SugestaoViagemService(cargas, caminhoes, capacidade, 50).sugerir();

        assertEquals(2, resultado.sugestoes().size());
        assertEquals(2, resultado.sugestoes().get(0).cargaIds().size(), "Campinas: A e B no mesmo caminhão");
        assertEquals(List.of(c.getId()), resultado.sugestoes().get(1).cargaIds());
        assertTrue(resultado.naoAlocadas().isEmpty());
    }

    @Test
    void sugestaoInformaMotivoQuandoNaoHaCaminhaoQueComporte() {
        Carga pesada = carga("Pesada", 20000, "Campinas");
        CargaRepository cargas = mock(CargaRepository.class);
        CaminhaoRepository caminhoes = mock(CaminhaoRepository.class);
        when(cargas.findByStatusAndSolicitacaoIsNull(StatusCarga.PENDENTE)).thenReturn(List.of(pesada));
        when(caminhoes.findAll()).thenReturn(List.of(caminhao(new BigDecimal("16000"), new BigDecimal("6000"))));

        var resultado = new SugestaoViagemService(cargas, caminhoes, capacidade, 50).sugerir();

        assertTrue(resultado.sugestoes().isEmpty());
        assertEquals(1, resultado.naoAlocadas().size());
        assertFalse(resultado.naoAlocadas().get(0).motivo().isBlank());
    }

    @Test
    void imagemComTipoFalsoERecusada() {
        String textoDisfarcado = "data:image/png;base64," + Base64.getEncoder().encodeToString("<script>alert(1)</script>".getBytes());
        assertThrows(RegraNegocioException.class, () -> ImagemDataUrl.decodificar(textoDisfarcado, 1000, "Assinatura"));
        String png = "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0});
        assertEquals("image/png", ImagemDataUrl.decodificar(png, 1000, "Assinatura").contentType());
        assertThrows(RegraNegocioException.class, () -> ImagemDataUrl.decodificar(png, 5, "Assinatura"), "limite de tamanho");
    }

    @Test
    void documentoDoRecebedorSaiMascarado() {
        assertEquals("***.456.789-**", ComprovanteEntregaResponse.mascarar("12345678901"));
        assertEquals("****567", ComprovanteEntregaResponse.mascarar("1234567"));
        assertNull(ComprovanteEntregaResponse.mascarar(null));
    }

    // ---------- fixtures ----------

    private static Caminhao caminhao(BigDecimal pbt, BigDecimal tara) {
        TipoCarroceria bau = new TipoCarroceria();
        bau.setId(1L);
        bau.setNome("Baú");
        Carroceria c = new Carroceria();
        c.setId(IDS.getAndIncrement());
        c.setTipoCarroceria(bau);
        c.setCapacidadePesoKg(new BigDecimal("8000"));
        c.setPesoProprioKg(new BigDecimal("2000"));
        c.setComprimentoCarroceria(new BigDecimal("7"));
        c.setLarguraCarroceria(new BigDecimal("2.5"));
        c.setAlturaCarroceria(new BigDecimal("2.6"));
        Caminhao t = new Caminhao();
        t.setId(IDS.getAndIncrement());
        t.setPlaca("ABC1D23");
        t.setCarroceria(c);
        t.setCapacidadePesoKg(pbt);
        t.setTaraKg(tara);
        t.setAlturaTotalM(new BigDecimal("3.9"));
        t.setLarguraTotalM(new BigDecimal("2.6"));
        t.setComprimentoTotalM(new BigDecimal("10.5"));
        t.setStatus(StatusCaminhao.DISPONIVEL);
        return t;
    }

    private static Carga carga(String descricao, int pesoKg, String cidade) {
        TipoCarga tipo = new TipoCarga();
        tipo.setNome("Seca");
        tipo.setPermiteCompartilhamento(true);
        Endereco e = new Endereco();
        e.setLogradouro("Rua X");
        e.setCidade(cidade);
        e.setUf("SP");
        Cliente cliente = new Cliente();
        cliente.setNome("Cliente " + descricao);
        cliente.setEndereco(e);
        Carga c = new Carga();
        c.setId(IDS.getAndIncrement());
        c.setDescricao(descricao);
        c.setTipoCarga(tipo);
        c.setCliente(cliente);
        c.setQuantidadeCaixas(1);
        c.setPesoCaixaKg(BigDecimal.valueOf(pesoKg));
        c.setComprimentoCaixa(BigDecimal.ONE);
        c.setLarguraCaixa(BigDecimal.ONE);
        c.setAlturaCaixa(BigDecimal.ONE);
        c.setPrazoEntrega(LocalDate.now().plusDays(3));
        c.setStatus(StatusCarga.PENDENTE);
        return c;
    }
}
