package br.com.logistica.logistica.controller.dto;

import br.com.logistica.logistica.model.Caminhao;
import br.com.logistica.logistica.model.Carroceria;
import br.com.logistica.logistica.model.TipoCarroceria;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CaminhaoDTO(
        UUID id,
        @NotBlank(message = "campo obrigatório")
    @Size(min = 7, max = 7, message = "campo fora do tamanho padrão")
    String placa,
        @NotBlank(message = "campo obrigatório")
    @Size(min = 2, max = 60, message = "campo fora do tamanho padrão")
    String marca,
        @NotBlank(message = "campo obrigatório")
    @Size(min = 2, max = 80, message = "campo fora do tamanho padrão")
    String modelo,
        Integer anoFabricacao,
        BigDecimal capacidadePesoKg,
        Carroceria carroceria
        ){
    public Caminhao mapearParaCaminhao(){
        Caminhao caminhao = new Caminhao();
        caminhao.setPlaca(this.placa);
        caminhao.setMarca(this.marca);
        caminhao.setModelo(this.modelo);
        caminhao.setAnoFabricacao(this.anoFabricacao);
        caminhao.setCapacidadePesoKg(this.capacidadePesoKg);
        caminhao.setCarroceria(this.carroceria);
        return caminhao;
    }


}
