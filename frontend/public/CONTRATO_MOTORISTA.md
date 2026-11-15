# Contrato da API do motorista

O fluxo do motorista está disponível por API; a interface visual do motorista e a da logística ainda não fazem parte desta etapa.

## Autenticação

Configure `TMS_ADMIN_API_KEY` no processo do backend. Toda chamada `/api/**`, exceto login, exige o cabeçalho `X-TMS-Admin-Key` com essa chave. O backend não usa chave padrão. Em produção, use HTTPS e mantenha a chave fora do código-fonte.

A logística cria ou redefine as credenciais do motorista com `POST /api/motoristas/{id}/acesso`:

```json
{"usuario":"motorista.42","senha":"uma-senha-com-pelo-menos-10-caracteres"}
```

O login é `POST /api/motoristas/login`, sem chave logística:

```json
{"usuario":"motorista.42","senha":"uma-senha-com-pelo-menos-10-caracteres"}
```

A resposta contém `accessToken`, `tipo` (`Bearer`) e `expiraEm`. Use `Authorization: Bearer <accessToken>` nas rotas `/api/motorista/**`. A senha é armazenada com hash; o token aleatório é armazenado somente como hash e expira após 12 horas por padrão. Redefinir a senha revoga as sessões anteriores. Cinco senhas incorretas bloqueiam o login por 15 minutos.

## Fluxo em viagem

1. `GET /api/motorista/viagem-atual` retorna a viagem ativa, as paradas em ordem, o trajeto e a última posição conhecida. Retorna `204` se não houver viagem em andamento.
2. Envie posições por `POST /api/motorista/posicao`:

```json
{"latitude":-23.55052,"longitude":-46.63331,"precisaoMetros":8,"capturadaEm":"2026-11-12T22:30:00Z"}
```

   `capturadaEm` deve ser um timestamp ISO 8601 com fuso horário (UTC recomendado). A posição deve ter no máximo 120 segundos, precisão de até 100 metros e horário crescente. Esses limites são configuráveis por `TMS_DRIVER_MAX_GPS_AGE_SECONDS` e `TMS_DRIVER_MAX_GPS_ACCURACY_METERS`.
3. Ao chegar, confirme apenas a próxima entrega com `POST /api/motorista/cargas/{cargaId}/confirmar-entrega`:

```json
{
  "nomeRecebedor": "Joana Silva",
  "documentoRecebedor": "12345678901",
  "observacao": "Deixado na portaria",
  "assinatura": "data:image/png;base64,iVBORw0...",
  "foto": "data:image/jpeg;base64,/9j/4AAQ..."
}
```

   `nomeRecebedor` e `assinatura` são obrigatórios; `documentoRecebedor` (só números), `observacao` e `foto` (da mercadoria ou do canhoto, não da pessoa) são opcionais. As imagens são conferidas pelo conteúdo binário (só PNG ou JPEG), com limite de 300 KB para a assinatura e 2 MB para a foto. O backend exige uma posição recente dentro de `TMS_ARRIVAL_RADIUS_METERS` (150 m por padrão), grava a distância no comprovante, muda somente aquela carga para `ENTREGUE` e recalcula a previsão das paradas seguintes. O app lê o GPS no momento da confirmação, para não esbarrar em posição antiga com o caminhão parado.
4. Depois de todas as cargas entregues e de uma posição recente no CD, `POST /api/motorista/retorno/confirmar` conclui a viagem e libera caminhão e motorista.
5. `POST /api/motorista/logout` revoga a sessão atual.

As posições GPS nunca marcam uma entrega automaticamente. A logística consulta o histórico de posições em `GET /api/viagens/{id}/posicoes` e os comprovantes em `GET /api/viagens/{id}/comprovantes-entrega`, usando `X-TMS-Admin-Key`.

## Variáveis de ambiente

- `TMS_ADMIN_API_KEY`: chave da API logística, obrigatória para acessar as demais rotas `/api/**`.
- `TMS_DRIVER_SESSION_HOURS`: duração da sessão (padrão `12`).
- `TMS_DRIVER_MAX_GPS_AGE_SECONDS`: idade máxima do GPS (padrão `120`).
- `TMS_DRIVER_MAX_GPS_ACCURACY_METERS`: precisão máxima aceita (padrão `100`).
- `TMS_ARRIVAL_RADIUS_METERS`: distância máxima da parada/CD para confirmar entrega/retorno (padrão `150`).
