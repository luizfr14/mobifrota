package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.controller.common.CrudController;
import br.com.logistica.logistica.model.Carroceria;
import br.com.logistica.logistica.repository.CarroceriaRepository;
import br.com.logistica.logistica.service.ConflitoException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/carrocerias")
public class CarroceriaController extends CrudController<Carroceria> {
    public CarroceriaController(CarroceriaRepository r) { super(r, Carroceria::setId); }

    @Override
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        Carroceria carroceria = repository.findById(id).orElse(null);
        if (carroceria == null) return ResponseEntity.notFound().build();
        if (carroceria.getCaminhao() != null) {
            throw new ConflitoException("Esta carroceria está instalada no caminhão " + carroceria.getCaminhao().getPlaca()
                    + ". Troque a carroceria do caminhão antes de excluí-la.");
        }
        return super.excluir(id);
    }
}
