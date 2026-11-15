package br.com.logistica.logistica.service;

import java.util.Base64;

/**
 * Decodifica e valida imagens recebidas como data URL. Confere a assinatura binária do arquivo
 * (não confia no tipo declarado pelo cliente) e limita o tamanho.
 */
public final class ImagemDataUrl {
    public record Imagem(String contentType, byte[] dados) { }

    private ImagemDataUrl() { }

    public static Imagem decodificar(String dataUrl, int maxBytes, String rotulo) {
        if (dataUrl == null || dataUrl.isBlank()) throw new RegraNegocioException(rotulo + " ausente.");
        int virgula = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:image/") || virgula < 0 || !dataUrl.substring(0, virgula).endsWith(";base64")) {
            throw new RegraNegocioException(rotulo + " em formato inválido.");
        }
        byte[] dados;
        try {
            dados = Base64.getDecoder().decode(dataUrl.substring(virgula + 1));
        } catch (IllegalArgumentException e) {
            throw new RegraNegocioException(rotulo + " em formato inválido.");
        }
        if (dados.length == 0) throw new RegraNegocioException(rotulo + " vazia.");
        if (dados.length > maxBytes) throw new RegraNegocioException(rotulo + " excede o limite de " + (maxBytes / 1024) + " KB.");
        String tipo = tipoReal(dados);
        if (tipo == null) throw new RegraNegocioException(rotulo + ": envie uma imagem PNG ou JPEG.");
        return new Imagem(tipo, dados);
    }

    private static String tipoReal(byte[] d) {
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        return null;
    }
}
