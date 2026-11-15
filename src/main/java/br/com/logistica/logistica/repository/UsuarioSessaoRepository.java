package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.UsuarioSessao;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UsuarioSessaoRepository extends JpaRepository<UsuarioSessao, Long> {
    /** Usado pelo filtro de autenticação (fora de transação): o usuário vem carregado junto. */
    @EntityGraph(attributePaths = "usuario")
    Optional<UsuarioSessao> findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(String tokenHash, LocalDateTime agora);

    List<UsuarioSessao> findByUsuarioIdAndRevogadaEmIsNull(Long usuarioId);
}
