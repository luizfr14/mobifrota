package br.com.logistica.logistica;

import br.com.logistica.logistica.model.Motorista;
import br.com.logistica.logistica.model.MotoristaAcesso;
import br.com.logistica.logistica.repository.MotoristaAcessoRepository;
import br.com.logistica.logistica.repository.MotoristaRepository;
import br.com.logistica.logistica.repository.MotoristaSessaoRepository;
import br.com.logistica.logistica.service.MotoristaAcessoService;
import br.com.logistica.logistica.service.CredenciaisInvalidasException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MotoristaAcessoServiceTests {
 private MotoristaAcessoRepository acessos;
 private MotoristaRepository motoristas;
 private MotoristaSessaoRepository sessoes;
 private MotoristaAcessoService service;
 private MotoristaAcesso acesso;
 @BeforeEach void setup(){
  acessos=mock(MotoristaAcessoRepository.class);motoristas=mock(MotoristaRepository.class);sessoes=mock(MotoristaSessaoRepository.class);
  service=new MotoristaAcessoService(acessos,motoristas,sessoes,PasswordEncoderFactories.createDelegatingPasswordEncoder(),12);
  Motorista m=new Motorista();m.setId(7L);m.setAtivo(true);acesso=new MotoristaAcesso();acesso.setId(2L);acesso.setMotorista(m);acesso.setUsuario("motorista.7");
  acesso.setSenhaHash(PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("SenhaSegura123!"));acesso.setAtivo(true);
 }
 @Test void loginCreatesOpaqueSessionAndStoresOnlyHash(){
  when(acessos.findByUsuarioForUpdate("motorista.7")).thenReturn(java.util.Optional.of(acesso));
  when(sessoes.save(any())).thenAnswer(i->i.getArgument(0));
  var response=service.login("motorista.7","SenhaSegura123!");
  assertEquals("Bearer",response.tipo());assertNotNull(response.accessToken());assertNotEquals(response.accessToken(),"SenhaSegura123!");
  verify(sessoes).save(argThat(s->s.getTokenHash().length()==64&&!s.getTokenHash().equals(response.accessToken())&&s.getExpiraEm().isAfter(s.getCriadaEm())));
 }
 @Test void invalidPasswordIncrementsFailuresAndDoesNotCreateSession(){
  when(acessos.findByUsuarioForUpdate("motorista.7")).thenReturn(java.util.Optional.of(acesso));
  assertThrows(CredenciaisInvalidasException.class,()->service.login("motorista.7","errada"));
  assertEquals(1,acesso.getFalhasLogin());verify(acessos).save(acesso);verifyNoInteractions(sessoes);
 }
 @Test void fifthInvalidPasswordTemporarilyLocksAccount(){
  acesso.setFalhasLogin(4);when(acessos.findByUsuarioForUpdate("motorista.7")).thenReturn(java.util.Optional.of(acesso));
  assertThrows(CredenciaisInvalidasException.class,()->service.login("motorista.7","errada"));
  assertEquals(0,acesso.getFalhasLogin());assertNotNull(acesso.getBloqueadoAte());verify(acessos).save(acesso);
 }
 @Test void unknownUserGetsSameCredentialError(){
  when(acessos.findByUsuarioForUpdate("desconhecido")).thenReturn(java.util.Optional.empty());
  var e=assertThrows(CredenciaisInvalidasException.class,()->service.login("desconhecido","errada"));
  assertEquals("Usuário ou senha inválidos.",e.getMessage());verifyNoInteractions(sessoes);
 }
}
