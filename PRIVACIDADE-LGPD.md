# Privacidade e LGPD — Mobi Frota

Inventário dos dados pessoais tratados pelo sistema, com finalidade, base legal provável e medidas adotadas.
É um levantamento técnico para o TCC, não um parecer jurídico. Uma operação real precisaria de revisão pelo
encarregado (DPO) da empresa.

## Dados tratados

| Titular | Dados | Finalidade | Base legal (LGPD, art. 7º) | Onde aparece |
|---|---|---|---|---|
| Motorista | nome, CPF, nº e categoria da CNH, validade, telefone | escala e conferência da habilitação exigida para dirigir caminhão | execução de contrato (V) e obrigação legal (II) | só para a logística |
| Motorista | localização GPS | acompanhar a viagem e comprovar a chegada à parada | execução de contrato (V) e legítimo interesse (IX) | só para a logística |
| Motorista | usuário e senha | acesso ao app | execução de contrato (V) | senha guardada só como hash (bcrypt) |
| Recebedor | nome, documento (opcional), assinatura, foto opcional da mercadoria/canhoto | comprovante de entrega | execução de contrato (V) e exercício regular de direitos (VI) | só para a logística; documento mascarado (`***.456.789-**`) |
| Cliente (destinatário) | nome, CPF/CNPJ, endereço, telefone, e-mail | entregar a carga | execução de contrato (V) | só para a logística |

## Medidas adotadas no sistema

- **Minimização (art. 6º, III):**
  - a localização só é registrada com uma viagem em andamento e com o GPS ligado pelo próprio motorista;
  - a foto do comprovante deve mostrar a mercadoria ou o canhoto, não a pessoa;
  - o documento do recebedor é opcional.
- **Rastreio público:**
  - o link usa um código aleatório de 128 bits, inviável de adivinhar;
  - a página mostra apenas status, previsão e cidade de destino. Não mostra nomes, descrição da carga, placa nem a posição do caminhão: a localização é dado pessoal do motorista, e a posição de um caminhão carregado é informação sensível do ponto de vista de roubo de carga;
  - o link expira 7 dias após a entrega (`TMS_RASTREIO_DIAS`).
- **Segurança (art. 46):**
  - imagens do comprovante só são servidas com a chave da logística e com `Cache-Control: no-store`;
  - o tipo real das imagens é conferido pelo conteúdo do arquivo;
  - o token de sessão do motorista é guardado só como hash, expira e pode ser revogado;
  - o login é bloqueado após 5 tentativas erradas.

## Lacunas conhecidas (a resolver antes de uso real)

1. **Retenção:** não há rotina de descarte. Falta definir prazos, por exemplo:
   - posições GPS: N meses;
   - comprovantes: o prazo prescricional das obrigações do contrato de transporte;

   e criar uma rotina que apague ou anonimize os dados ao fim desses prazos.
2. **Acesso da logística por chave única:** não identifica qual operador acessou ou alterou os dados, então não há trilha de auditoria por pessoa. O ideal é login individual com perfis.
3. **Direitos do titular (art. 18):** não há tela para exportar ou corrigir os dados de um titular a pedido dele; hoje só a logística edita os cadastros.
4. **Aviso de privacidade:** o app do motorista e a página de rastreio exibem avisos curtos, mas falta um texto completo de política de privacidade.
5. **Transferência a terceiros:** os endereços são enviados à HERE (geocodificação e rotas), um operador fora do Brasil. Isso deve constar na política, e o contrato com o fornecedor deve cobrir a transferência internacional (art. 33).

## Fora do escopo, mas relevante para uma operação real

- **Documentos fiscais do transporte (CT-e, MDF-e):** o sistema é operacional e não os emite.
- **Lei 13.103/2015 (Lei do Motorista):** a previsão de chegada não inclui as pausas obrigatórias de descanso, então viagens longas têm previsão otimista. O sistema também não controla a jornada.
