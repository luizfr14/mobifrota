package br.com.logistica.logistica.service;

import br.com.logistica.logistica.model.Usuario;
import br.com.logistica.logistica.model.UsuarioSessao;
import br.com.logistica.logistica.model.enums.PerfilUsuario;
import br.com.logistica.logistica.repository.UsuarioRepository;
import br.com.logistica.logistica.repository.UsuarioSessaoRepository;
import br.com.logistica.logistica.security.TmsAuthenticationFilter;
import br.com.logistica.logistica.security.UsuarioPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Login individual da logística.
 * <ul>
 *   <li>Senha só como hash bcrypt; token de sessão aleatório (256 bits) guardado só como hash SHA-256.</li>
 *   <li>5 senhas erradas bloqueiam a conta por 15 minutos (proteção contra tentativa e erro).</li>
 *   <li>Mesma mensagem para e-mail inexistente e senha errada (não revela quais e-mails existem).</li>
 *   <li>O primeiro administrador só pode ser criado com a chave de instalação (tms.admin-api-key)
 *       e apenas enquanto não houver nenhum usuário.</li>
 * </ul>
 */
@Service
public class UsuarioService {
    private static final Logger LOG = LoggerFactory.getLogger(UsuarioService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String HASH_FICTICIO = "{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7pHOL4NN1G9oZJpCjA4E1W6";
    private static final int MAX_FALHAS = 5;
    private static final int MINUTOS_BLOQUEIO = 15;

    private final UsuarioRepository usuarios;
    private final UsuarioSessaoRepository sessoes;
    private final PasswordEncoder encoder;
    private final String chaveInstalacao;
    private final int horasSessao;

    public record Sessao(String accessToken, String tipo, LocalDateTime expiraEm, String nome, String email, PerfilUsuario perfil) { }

    public UsuarioService(UsuarioRepository usuarios, UsuarioSessaoRepository sessoes, PasswordEncoder encoder,
                          @Value("${tms.admin-api-key:}") String chaveInstalacao,
                          @Value("${tms.user-session-hours:10}") int horasSessao) {
        this.usuarios = usuarios;
        this.sessoes = sessoes;
        this.encoder = encoder;
        this.chaveInstalacao = chaveInstalacao;
        this.horasSessao = horasSessao;
        if (chaveInstalacao == null || chaveInstalacao.isBlank()) {
            LOG.warn("tms.admin-api-key (chave de instalação) não configurada: não será possível criar o primeiro administrador.");
        } else if (chaveInstalacao.length() < 16 || chaveInstalacao.equals("minha-chave-123")) {
            LOG.warn("A chave de instalação (tms.admin-api-key) é fraca. Troque por uma chave longa e aleatória antes de publicar o sistema.");
        }
    }

    /** Usuário logado na requisição atual (vazio para motorista, rastreio público ou tarefas internas). */
    public static Optional<UsuarioPrincipal> atual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof UsuarioPrincipal p ? Optional.of(p) : Optional.empty();
    }

    /** Nome para o histórico de ações ("quem fez"). */
    public static String autorAtual() {
        return atual().map(UsuarioPrincipal::nome).orElse("Sistema");
    }

    @Transactional(readOnly = true)
    public boolean setupNecessario() {
        return usuarios.count() == 0;
    }

    /** Cria o primeiro administrador. Só funciona com a chave de instalação e com o banco sem usuários. */
    @Transactional
    public synchronized Sessao configurarPrimeiroAdmin(String chave, String nome, String email, String senha) {
        if (!setupNecessario()) throw new ConflitoException("O sistema já tem usuários. Entre com seu e-mail e senha.");
        if (chaveInstalacao == null || chaveInstalacao.isBlank()) {
            throw new RegraNegocioException("A chave de instalação não está configurada no servidor (tms.admin-api-key).");
        }
        if (chave == null || !MessageDigest.isEqual(chaveInstalacao.getBytes(StandardCharsets.UTF_8), chave.getBytes(StandardCharsets.UTF_8))) {
            LOG.warn("Tentativa de configuração inicial com chave de instalação incorreta.");
            throw new CredenciaisInvalidasException("Chave de instalação incorreta.");
        }
        Usuario u = novo(nome, email, senha, PerfilUsuario.ADMIN);
        LOG.info("Primeiro administrador criado: {}", u.getEmail());
        return abrirSessao(u);
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public Sessao login(String email, String senha) {
        LocalDateTime agora = LocalDateTime.now();
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            encoder.matches("x", HASH_FICTICIO);
            throw new CredenciaisInvalidasException("E-mail ou senha inválidos.");
        }
        Usuario u = usuarios.findByEmailForUpdate(normalizarEmail(email)).orElse(null);
        if (u == null) {
            encoder.matches(senha, HASH_FICTICIO); // mesmo custo de tempo: não revela se o e-mail existe
            throw new CredenciaisInvalidasException("E-mail ou senha inválidos.");
        }
        if (u.getBloqueadoAte() != null && u.getBloqueadoAte().isAfter(agora)) {
            encoder.matches(senha, u.getSenhaHash());
            throw new CredenciaisInvalidasException("Muitas tentativas erradas. Aguarde alguns minutos e tente de novo.");
        }
        if (!u.isAtivo() || !encoder.matches(senha, u.getSenhaHash())) {
            int falhas = u.getFalhasLogin() + 1;
            u.setFalhasLogin(falhas);
            if (falhas >= MAX_FALHAS) {
                u.setBloqueadoAte(agora.plusMinutes(MINUTOS_BLOQUEIO));
                u.setFalhasLogin(0);
                LOG.warn("Conta {} bloqueada por {} min após {} senhas erradas.", u.getEmail(), MINUTOS_BLOQUEIO, MAX_FALHAS);
            }
            usuarios.save(u);
            throw new CredenciaisInvalidasException("E-mail ou senha inválidos.");
        }
        u.setFalhasLogin(0);
        u.setBloqueadoAte(null);
        u.setUltimoAcessoEm(agora);
        usuarios.save(u);
        return abrirSessao(u);
    }

    @Transactional
    public void logout(Long sessaoId) {
        sessoes.findById(sessaoId).ifPresent(s -> { s.setRevogadaEm(LocalDateTime.now()); sessoes.save(s); });
    }

    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarios.findAll().stream().sorted((a, b) -> a.getNome().compareToIgnoreCase(b.getNome())).toList();
    }

    @Transactional
    public Usuario criar(String nome, String email, String senha, PerfilUsuario perfil) {
        if (senha == null || senha.isBlank()) throw new RegraNegocioException("Defina uma senha inicial para o usuário.");
        return novo(nome, email, senha, perfil);
    }

    @Transactional
    public Usuario atualizar(Long id, String nome, String email, PerfilUsuario perfil, boolean ativo, String novaSenha) {
        Usuario u = usuarios.findById(id).orElseThrow(() -> new RegraNegocioException("Usuário não encontrado."));
        Long ator = atual().map(UsuarioPrincipal::usuarioId).orElse(null);
        boolean deixaDeSerAdminAtivo = u.getPerfil() == PerfilUsuario.ADMIN && u.isAtivo() && (perfil != PerfilUsuario.ADMIN || !ativo);
        if (deixaDeSerAdminAtivo && usuarios.countByPerfilAndAtivoTrue(PerfilUsuario.ADMIN) <= 1) {
            throw new ConflitoException("Este é o último administrador ativo. Crie outro administrador antes.");
        }
        if (id.equals(ator) && !ativo) throw new ConflitoException("Você não pode desativar o próprio usuário.");
        String emailNormalizado = normalizarEmail(email);
        usuarios.findByEmailIgnoreCase(emailNormalizado).filter(o -> !o.getId().equals(id))
                .ifPresent(o -> { throw new ConflitoException("Já existe um usuário com este e-mail."); });
        u.setNome(nome.trim());
        u.setEmail(emailNormalizado);
        u.setPerfil(perfil);
        u.setAtivo(ativo);
        boolean revogar = !ativo;
        if (novaSenha != null && !novaSenha.isBlank()) {
            validarSenha(novaSenha);
            u.setSenhaHash(encoder.encode(novaSenha));
            u.setFalhasLogin(0);
            u.setBloqueadoAte(null);
            revogar = true;
        }
        if (revogar) revogarSessoes(u.getId()); // senha nova ou usuário desativado: derruba sessões abertas
        return usuarios.save(u);
    }

    private Usuario novo(String nome, String email, String senha, PerfilUsuario perfil) {
        validarSenha(senha);
        String emailNormalizado = normalizarEmail(email);
        if (usuarios.findByEmailIgnoreCase(emailNormalizado).isPresent()) throw new ConflitoException("Já existe um usuário com este e-mail.");
        Usuario u = new Usuario();
        u.setNome(nome.trim());
        u.setEmail(emailNormalizado);
        u.setSenhaHash(encoder.encode(senha));
        u.setPerfil(perfil == null ? PerfilUsuario.OPERADOR : perfil);
        u.setAtivo(true);
        u.setCriadoEm(LocalDateTime.now());
        return usuarios.save(u);
    }

    private Sessao abrirSessao(Usuario u) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime agora = LocalDateTime.now();
        UsuarioSessao s = new UsuarioSessao();
        s.setUsuario(u);
        s.setTokenHash(TmsAuthenticationFilter.sha256(token));
        s.setCriadaEm(agora);
        s.setExpiraEm(agora.plusHours(horasSessao));
        sessoes.save(s);
        return new Sessao(token, "Bearer", s.getExpiraEm(), u.getNome(), u.getEmail(), u.getPerfil());
    }

    private void revogarSessoes(Long usuarioId) {
        LocalDateTime agora = LocalDateTime.now();
        sessoes.findByUsuarioIdAndRevogadaEmIsNull(usuarioId).forEach(s -> { s.setRevogadaEm(agora); sessoes.save(s); });
    }

    private static void validarSenha(String senha) {
        if (senha == null || senha.length() < 10) throw new RegraNegocioException("A senha deve ter pelo menos 10 caracteres.");
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) throw new RegraNegocioException("A senha é longa demais (máximo de 72 bytes).");
    }

    private static String normalizarEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
