package br.com.logistica.logistica.service;

import br.com.logistica.logistica.controller.dto.MotoristaSessaoResponse;
import br.com.logistica.logistica.model.MotoristaAcesso;
import br.com.logistica.logistica.model.MotoristaSessao;
import br.com.logistica.logistica.repository.MotoristaAcessoRepository;
import br.com.logistica.logistica.repository.MotoristaRepository;
import br.com.logistica.logistica.repository.MotoristaSessaoRepository;
import br.com.logistica.logistica.security.TmsAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

@Service
public class MotoristaAcessoService {
    private final MotoristaAcessoRepository acessos;
    private final MotoristaRepository motoristas;
    private final MotoristaSessaoRepository sessoes;
    private final PasswordEncoder encoder;
    private final int horasSessao;
    private static final SecureRandom RANDOM = new SecureRandom();
    public MotoristaAcessoService(MotoristaAcessoRepository a, MotoristaRepository m, MotoristaSessaoRepository s, PasswordEncoder e,
                                  @Value("${tms.driver-session-hours:12}") int horasSessao) {
        acessos=a;motoristas=m;sessoes=s;encoder=e;this.horasSessao=horasSessao;
    }
    @Transactional(noRollbackFor=RegraNegocioException.class)
    public void provisionar(Long motoristaId, String usuario, String senha) {
        exigirSenhaBcrypt(senha);
        var motorista=motoristas.findById(motoristaId).orElseThrow(()->new RegraNegocioException("Motorista não encontrado."));
        String normalizado=usuario.trim().toLowerCase(java.util.Locale.ROOT);
        var acesso=acessos.findByMotoristaId(motoristaId).orElseGet(MotoristaAcesso::new);
        acesso.setMotorista(motorista); acesso.setUsuario(normalizado); acesso.setSenhaHash(encoder.encode(senha));
        acesso.setAtivo(true); acesso.setFalhasLogin(0); acesso.setBloqueadoAte(null);
        acessos.save(acesso);
        // Password changes invalidate all existing sessions.
        sessoes.findByMotoristaIdAndRevogadaEmIsNull(motoristaId).forEach(s->{s.setRevogadaEm(LocalDateTime.now());sessoes.save(s);});
    }
    @Transactional(noRollbackFor=CredenciaisInvalidasException.class)
    public MotoristaSessaoResponse login(String usuario, String senha) {
        LocalDateTime now=LocalDateTime.now();
        String dummy="{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7pHOL4NN1G9oZJpCjA4E1W6";
        if(senha.getBytes(StandardCharsets.UTF_8).length>72){encoder.matches(senha,dummy);throw new CredenciaisInvalidasException();}
        var acesso=acessos.findByUsuarioForUpdate(usuario.trim()).orElse(null);
        // The dummy hash still incurs a real password verification for unknown users.
        if(acesso==null){encoder.matches(senha,dummy); throw new CredenciaisInvalidasException();}
        if(!acesso.isAtivo()||!acesso.getMotorista().isAtivo()||(acesso.getBloqueadoAte()!=null&&acesso.getBloqueadoAte().isAfter(now))) {
            encoder.matches(senha,acesso.getSenhaHash()); throw new CredenciaisInvalidasException();
        }
        if(!encoder.matches(senha,acesso.getSenhaHash())) {
            int falhas=acesso.getFalhasLogin()+1; acesso.setFalhasLogin(falhas);
            if(falhas>=5){acesso.setBloqueadoAte(now.plusMinutes(15));acesso.setFalhasLogin(0);} acessos.save(acesso);
            throw new CredenciaisInvalidasException();
        }
        acesso.setFalhasLogin(0);acesso.setBloqueadoAte(null);acessos.save(acesso);
        byte[] tokenBytes=new byte[32];RANDOM.nextBytes(tokenBytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        MotoristaSessao sessao=new MotoristaSessao();sessao.setMotorista(acesso.getMotorista());sessao.setTokenHash(TmsAuthenticationFilter.sha256(token));
        sessao.setCriadaEm(now);sessao.setExpiraEm(now.plusHours(horasSessao));sessoes.save(sessao);
        return new MotoristaSessaoResponse(token,"Bearer",sessao.getExpiraEm());
    }
    /** Apaga login e sessões do motorista (usado antes de excluir o cadastro dele). */
    @Transactional public void removerAcesso(Long motoristaId) {
        sessoes.deleteByMotoristaId(motoristaId);
        acessos.findByMotoristaId(motoristaId).ifPresent(acessos::delete);
        acessos.flush();
    }
    /** Usuário de login de cada motorista que já tem acesso (para a tela mostrar quem já pode entrar). */
    @Transactional(readOnly = true) public java.util.Map<Long, String> usuariosPorMotorista() {
        java.util.Map<Long, String> resultado = new java.util.HashMap<>();
        acessos.findAll().forEach(a -> { if (a.isAtivo()) resultado.put(a.getMotorista().getId(), a.getUsuario()); });
        return resultado;
    }
    @Transactional public void logout(Long sessaoId) {
        sessoes.findById(sessaoId).ifPresent(s->{s.setRevogadaEm(LocalDateTime.now());sessoes.save(s);});
    }
    private void exigirSenhaBcrypt(String senha){if(senha.getBytes(StandardCharsets.UTF_8).length>72)throw new RegraNegocioException("Senha excede o limite de 72 bytes suportado pelo algoritmo seguro.");}
}
