package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.ComprovanteEntrega;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ComprovanteEntregaRepository extends JpaRepository<ComprovanteEntrega, Long> {
    List<ComprovanteEntrega> findBySolicitacaoIdOrderByEntregueEmAsc(Long solicitacaoId);
    List<ComprovanteEntrega> findByEntregueEmGreaterThanEqualOrderByEntregueEmAsc(LocalDateTime inicio);
    Optional<ComprovanteEntrega> findByCargaId(Long cargaId);
}
