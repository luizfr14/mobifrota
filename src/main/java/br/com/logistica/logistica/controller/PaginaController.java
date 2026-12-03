package br.com.logistica.logistica.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * No site publicado, a tela (React) é servida pelo próprio backend. O link de rastreio enviado ao
 * destinatário (/rastreio/{codigo}) é uma rota da tela, não um arquivo: devolve a página principal,
 * que lê o código no endereço e consulta a API pública.
 */
@Controller
public class PaginaController {

    @GetMapping("/rastreio/{codigo}")
    public String rastreio() {
        return "forward:/index.html";
    }
}
