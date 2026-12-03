# Mobi Frota

Sistema de gestão de transporte (TMS) do nosso TCC.

**Site no ar:** https://mobifrota.up.railway.app

---

## Rodar no seu computador

### 1. Instale (uma vez só)

- [Java 21 (Temurin)](https://adoptium.net)
- [Node.js LTS](https://nodejs.org)
- [Git](https://git-scm.com)

### 2. Baixe o projeto (uma vez só)

```powershell
git clone https://github.com/luizfr14/tcc-mobifrota.git
cd tcc-mobifrota\frontend
npm install
```

### 3. Preencha as chaves (uma vez só)

Na pasta `config`, copie `application.properties.example` e renomeie a cópia para `application.properties`.
Abra o arquivo, apague o `#` do começo destas linhas e preencha:

| Linha | O que é |
|---|---|
| `spring.datasource.url` | endereço do banco (Supabase) |
| `spring.datasource.username` | usuário do banco |
| `spring.datasource.password` | senha do banco |
| `here.api-key` | chave da HERE (mapas e rotas) |

Peça os valores **no privado** a quem já tem. Esse arquivo não vai para o GitHub: nunca mande em grupo.

### 4. Ligue o sistema (sempre)

Abra **dois terminais** na pasta `tcc-mobifrota`.

**Terminal 1** (backend). Espere aparecer `Started LogisticaApplication`:
```powershell
git pull
.\rodar-backend.cmd
```

**Terminal 2** (tela):
```powershell
cd frontend
npm run dev
```

Abra **http://localhost:5173** e entre com seu usuário.

Para desligar: **Ctrl + C** nos dois terminais (se perguntar `S/N`, digite **S**).

---

## Bom saber

- O banco é o mesmo do site: o que você cadastra no localhost aparece no site, e vice-versa.
- Todo `git push` na `main` publica o site de novo (fica cerca de 1 minuto fora). **No dia da apresentação, ninguém dá push.**
- Usar logística e motorista ao mesmo tempo: abra o motorista em **outra aba**.
- **Apresentação sem estar no local da entrega:** o padrão é confirmar só a até 150 m da parada. Para liberar,
  acrescente `tms.arrival-radius-meters=20000000` e `tms.driver-max-gps-accuracy-meters=100000` no `application.properties`
  (no site: variáveis `TMS_ARRIVAL_RADIUS_METERS` e `TMS_DRIVER_MAX_GPS_ACCURACY_METERS`). Depois, remova.

## Deu problema?

| O que aparece | O que fazer |
|---|---|
| "Não foi possível falar com o servidor" | o backend ainda está ligando: espere o `Started` no terminal 1 |
| "Java 21 nao encontrado" | instale o Java 21 (passo 1) |
| "Falta o arquivo config\application.properties" | faça o passo 3 |
| Backend não conecta no banco (timeout) ou `tenant/user ... not found` | o Supabase pausa após 7 dias sem uso: no painel do Supabase, clique em **Restore project** e espere alguns minutos; se não for isso, a rede pode bloquear a porta 5432 (teste outra rede) |
| `password authentication failed` | senha do banco errada no `application.properties` |
| "Configure a chave HERE…" | falta a linha `here.api-key` (sem `#` na frente) |
| "Cadastre o endereço do centro de distribuição…" | administrador: **Centro de distribuição**, no menu |
| "Muitas tentativas…" | 5 senhas erradas seguidas: espere 15 minutos |
| `npm run dev` não acha `package.json` | rode dentro da pasta `frontend` |
| `Schema-validation` / `Validate failed` ao ligar | alguém mudou o banco sem seguir as regras abaixo: avise o grupo |

---

## Para quem mexe no código

- Sempre `git pull` antes de começar.
- **Mudou uma classe em `model/`?** Crie um arquivo novo em `src/main/resources/db/migration` com o próximo número
  (`V4__descricao.sql`, `V5__...`) e o SQL da mudança. O backend aplica sozinho ao ligar.
- **Nunca edite um `V...sql` que já foi para o GitHub**, e nunca altere tabelas pelo painel do Supabase (consultar e corrigir dados pode).

**Dados de demonstração** (cadastra caminhões, motoristas, clientes e cargas de exemplo; já foi rodado, só use se o banco for zerado):
```powershell
powershell -ExecutionPolicy Bypass -File .\dados-demo.ps1 -Api https://mobifrota.up.railway.app
```

**Site (Railway):** publica sozinho a cada push na `main`. As variáveis (`PORT=8080`, `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `HERE_API_KEY`) ficam em **Variables** no painel do Railway;
depois de mudar, clique em **Apply changes**. Se o endereço do site mudar, cadastre também `TMS_CORS_ALLOWED_ORIGINS=https://NOVO-ENDERECO`.

Privacidade e LGPD: [PRIVACIDADE-LGPD.md](PRIVACIDADE-LGPD.md).
