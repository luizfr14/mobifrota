package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.service.IndicadoresService;
import br.com.logistica.logistica.service.RegraNegocioException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/indicadores")
public class IndicadoresController {
    private final IndicadoresService indicadores;

    public IndicadoresController(IndicadoresService indicadores) { this.indicadores = indicadores; }

    @GetMapping
    public IndicadoresService.Indicadores calcular(@RequestParam(defaultValue = "30") int dias) {
        if (dias < 1 || dias > 365) throw new RegraNegocioException("Período inválido: escolha entre 1 e 365 dias.");
        return indicadores.calcular(dias);
    }
}
