package br.com.logistica.logistica;

import br.com.logistica.logistica.controller.MotoristaOperacaoController;
import br.com.logistica.logistica.controller.dto.PosicaoMotoristaRequest;
import br.com.logistica.logistica.model.*;
import br.com.logistica.logistica.model.enums.StatusSolicitacao;
import br.com.logistica.logistica.model.enums.StatusCarga;
import br.com.logistica.logistica.model.enums.StatusCaminhao;
import br.com.logistica.logistica.repository.*;
import br.com.logistica.logistica.security.MotoristaPrincipal;
import br.com.logistica.logistica.service.MotoristaAcessoService;
import br.com.logistica.logistica.service.PrevisaoChegadaService;
import br.com.logistica.logistica.controller.dto.ConfirmarEntregaRequest;
import br.com.logistica.logistica.service.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MotoristaOperacaoControllerTests {
 private SolicitacaoRepository viagens;private CargaRepository cargas;private ParadaViagemRepository paradas;
 private RastreamentoPosicaoRepository posicoes;private ComprovanteEntregaRepository comprovantes;private ComprovanteAnexoRepository anexos;private OcorrenciaRepository ocorrencias;
 private MotoristaOperacaoController controller;private Motorista motorista;private Solicitacao viagem;
 private final MotoristaPrincipal principal=new MotoristaPrincipal(8L,14L);
 /** Menor PNG válido para o teste (assinatura binária real de PNG). */
 private static final String PNG="data:image/png;base64,"+java.util.Base64.getEncoder().encodeToString(new byte[]{(byte)0x89,0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A,0,0,0,0});
 @BeforeEach void setup(){
  viagens=mock(SolicitacaoRepository.class);cargas=mock(CargaRepository.class);paradas=mock(ParadaViagemRepository.class);
  posicoes=mock(RastreamentoPosicaoRepository.class);comprovantes=mock(ComprovanteEntregaRepository.class);ocorrencias=mock(OcorrenciaRepository.class);
  anexos=mock(ComprovanteAnexoRepository.class);
  controller=new MotoristaOperacaoController(mock(MotoristaAcessoService.class),viagens,cargas,paradas,posicoes,comprovantes,anexos,ocorrencias,mock(PrevisaoChegadaService.class),120,100,150);
  motorista=new Motorista();motorista.setId(8L);motorista.setAtivo(true);viagem=new Solicitacao();viagem.setId(5L);viagem.setMotorista(motorista);viagem.setStatus(StatusSolicitacao.EM_TRANSITO);
  when(viagens.findByMotoristaIdAndStatusIn(eq(8L),any())).thenReturn(List.of(viagem));
 }
 @Test void gpsPingOnlyRecordsLocationAndDoesNotDeliverAnything(){
  when(viagens.findByIdForUpdate(5L)).thenReturn(Optional.of(viagem));
  when(posicoes.save(any())).thenAnswer(i->{RastreamentoPosicao p=i.getArgument(0);p.setId(90L);return p;});
  var response=controller.registrarPosicao(principal,new PosicaoMotoristaRequest(new BigDecimal("-23.5"),new BigDecimal("-46.6"),new BigDecimal("8"),java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)));
  assertEquals(201,response.getStatusCode().value());verify(posicoes).save(any(RastreamentoPosicao.class));
  verifyNoInteractions(cargas,paradas,comprovantes,ocorrencias);
 }
 @Test void staleGpsPingIsRejectedAndNotSaved(){
  when(viagens.findByIdForUpdate(5L)).thenReturn(Optional.of(viagem));
  assertThrows(RegraNegocioException.class,()->controller.registrarPosicao(principal,new PosicaoMotoristaRequest(BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ONE,java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(5))));
  verify(posicoes,never()).save(any());
 }
 @Test void deliveryMustBeAtTheNextPlannedStop(){
  Carga carga=new Carga();carga.setId(100L);
  ParadaViagem pending=new ParadaViagem();pending.setTipo(TipoParadaViagem.ENTREGA);pending.setCarga(carga);
  when(viagens.findByIdForUpdate(5L)).thenReturn(Optional.of(viagem));when(paradas.findFirstBySolicitacaoIdAndStatusOrderByOrdemAsc(5L,br.com.logistica.logistica.model.StatusParadaViagem.PENDENTE)).thenReturn(Optional.of(pending));
  assertThrows(RegraNegocioException.class,()->controller.confirmarEntrega(principal,101L,new ConfirmarEntregaRequest(null,"Maria",null,PNG,null)));
  verifyNoInteractions(comprovantes);verify(cargas,never()).save(any());
 }
 @Test void explicitDeliveryConfirmationChangesOnlyTheSelectedLoadAndCreatesProof(){
  Carga carga=new Carga();carga.setId(100L);carga.setDescricao("Caixas");carga.setStatus(StatusCarga.EM_TRANSITO);
  ParadaViagem pending=new ParadaViagem();pending.setId(11L);pending.setTipo(TipoParadaViagem.ENTREGA);pending.setCarga(carga);pending.setLatitude(new BigDecimal("-23.5"));pending.setLongitude(new BigDecimal("-46.6"));
  RastreamentoPosicao gps=new RastreamentoPosicao();gps.setSolicitacao(viagem);gps.setMotorista(motorista);gps.setLatitude(pending.getLatitude());gps.setLongitude(pending.getLongitude());gps.setPrecisaoMetros(new BigDecimal("8"));gps.setCapturadaEm(LocalDateTime.now(java.time.ZoneOffset.UTC));gps.setRecebidaEm(LocalDateTime.now(java.time.ZoneOffset.UTC));
  when(viagens.findByIdForUpdate(5L)).thenReturn(Optional.of(viagem));when(paradas.findFirstBySolicitacaoIdAndStatusOrderByOrdemAsc(5L,br.com.logistica.logistica.model.StatusParadaViagem.PENDENTE)).thenReturn(Optional.of(pending));
  when(cargas.findById(100L)).thenReturn(Optional.of(carga));when(posicoes.findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(5L,8L)).thenReturn(Optional.of(gps));
  when(comprovantes.save(any())).thenAnswer(i->{ComprovanteEntrega proof=i.getArgument(0);proof.setId(77L);return proof;});
  var response=controller.confirmarEntrega(principal,100L,new ConfirmarEntregaRequest(null,"Maria Souza",null,PNG,null));
  assertEquals(201,response.getStatusCode().value());assertEquals(StatusCarga.ENTREGUE,carga.getStatus());
  assertEquals(br.com.logistica.logistica.model.StatusParadaViagem.CONCLUIDA,pending.getStatus());assertEquals(100L,response.getBody().cargaId());
  verify(comprovantes).save(any(ComprovanteEntrega.class));verify(ocorrencias).save(any(Ocorrencia.class));
  verify(anexos).save(any(ComprovanteAnexo.class));assertEquals("Maria Souza",response.getBody().nomeRecebedor());assertTrue(response.getBody().temAssinatura());
 }
 @Test void returnCannotBeConfirmedWhileAnyLoadIsStillInTransit(){
  Carga carga=new Carga();carga.setStatus(StatusCarga.EM_TRANSITO);
  when(viagens.findByIdForUpdate(5L)).thenReturn(Optional.of(viagem));when(cargas.findBySolicitacaoIdOrderByOrdemEntregaAsc(5L)).thenReturn(List.of(carga));
  assertThrows(RegraNegocioException.class,()->controller.confirmarRetorno(principal));
  verify(viagens,never()).save(any());verifyNoInteractions(paradas,posicoes);
 }
}
