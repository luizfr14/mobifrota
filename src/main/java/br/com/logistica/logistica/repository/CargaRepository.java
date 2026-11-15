package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.Carga;
import br.com.logistica.logistica.model.enums.StatusCarga;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CargaRepository extends JpaRepository<Carga, Long> {
    List<Carga> findByStatusAndSolicitacaoIsNull(StatusCarga s);
    List<Carga> findBySolicitacaoIdOrderByOrdemEntregaAsc(Long id);
    Optional<Carga> findByCodigoRastreio(String codigoRastreio);
}
