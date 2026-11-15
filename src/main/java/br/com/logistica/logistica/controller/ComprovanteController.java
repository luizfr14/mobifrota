package br.com.logistica.logistica.controller;

import br.com.logistica.logistica.model.ComprovanteAnexo;
import br.com.logistica.logistica.repository.ComprovanteAnexoRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

/** Imagens dos comprovantes (assinatura/foto). Acesso restrito à logística (chave X-TMS-Admin-Key). */
@RestController
@RequestMapping("/api/comprovantes")
public class ComprovanteController {
    private final ComprovanteAnexoRepository anexos;

    public ComprovanteController(ComprovanteAnexoRepository anexos) { this.anexos = anexos; }

    @GetMapping("/{id}/{tipo}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> anexo(@PathVariable Long id, @PathVariable String tipo) {
        ComprovanteAnexo.Tipo t;
        try {
            t = ComprovanteAnexo.Tipo.valueOf(tipo.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
        return anexos.findByComprovanteIdAndTipo(id, t)
                .map(a -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(a.getContentType()))
                        .cacheControl(CacheControl.noStore()) // dado pessoal: não fica em cache do navegador/proxy
                        .header("X-Content-Type-Options", "nosniff")
                        .body(a.getDados()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
