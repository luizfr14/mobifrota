# Como rodar o Rota Certa

O banco é o do grupo, no **Supabase**: não precisa instalar PostgreSQL.

## Primeira vez (uma vez só)

1. Instale o **Java 21** ([Eclipse Temurin](https://adoptium.net)), o **Node.js LTS** e o **Git**.
   Não precisa trocar o Java padrão do computador: o projeto usa o 21 só no terminal dele.
2. Clone e instale as dependências da tela:
   ```powershell
   git clone https://github.com/luizfr14/tcc-mobifrota.git
   cd tcc-mobifrota\frontend
   npm install
   ```
3. Na pasta `config`, copie `application.properties.example` para `application.properties` e preencha
   (apague o `#` do começo das linhas que preencher):
   - as 3 linhas `spring.datasource.*`: host, usuário e senha do banco (peça no privado a quem já tem);
   - `here.api-key`: chave da HERE.

   O endereço do CD **não** fica aqui: ele é cadastrado no sistema, em **Configurações → Centro de distribuição**
   (só administrador), e vale para todo mundo.

   Esse arquivo **não vai para o GitHub**. Nunca o mande para ninguém nem o coloque em grupo aberto.

## Rodar (sempre)

Backend, no terminal 1. Está pronto quando aparecer `Started LogisticaApplication`:
```powershell
cd tcc-mobifrota
.\rodar-backend.cmd
```

Frontend, no terminal 2:
```powershell
cd tcc-mobifrota\frontend
npm run dev
```

Abra **http://localhost:5173**. Para desligar, aperte **Ctrl + C** em cada terminal
(se perguntar `Deseja finalizar o arquivo em lotes (S/N)?`, digite **S**).

Também dá para dar dois cliques em `rodar-backend.cmd` e `rodar-frontend.cmd`.

## Entrar

| Quem | Aba no login | O que digitar |
|---|---|---|
| Logística | Logística | seu **e-mail e senha** (o administrador cria em **Configurações → Usuários**) |
| Motorista | Motorista | usuário e senha criados em **Motoristas → ícone de chave 🔑** |

Para usar logística e motorista ao mesmo tempo, abra o motorista em **outra aba**.

Banco totalmente vazio? A tela pede **"Crie o administrador"**: use a chave de instalação
(`tms.admin-api-key` do `config\application.properties`), seu nome, e-mail e senha.

## Antes de mexer no código

- Rode `git pull` para pegar as mudanças do grupo.
- **Mudou uma entidade (`model/`)?** O backend não altera o banco sozinho. Crie um arquivo novo em
  `src/main/resources/db/migration` com o próximo número (`V3__descricao.sql`, `V4__...`) e o SQL da mudança
  (ex.: `ALTER TABLE caminhao ADD COLUMN eixos integer;`). Valor novo de enum também precisa de migração
  (veja o exemplo `V2__status_encerrada.sql`). Ao subir, o backend aplica sozinho o que falta.
- **Nunca edite um `V...sql` que já foi para o GitHub.** Para corrigir, crie outro.
- **Nunca altere tabelas pelo painel do Supabase.** Consultar e corrigir dados pelo painel pode.

## Usar um PostgreSQL local em vez do Supabase (opcional)

Instale o PostgreSQL 17, crie o banco `logistica` (usuário `postgres`, senha `postgres123`) e deixe as linhas
`spring.datasource.*` do `config\application.properties` com `#` no começo.

## Deu problema?

| Sintoma | Causa provável | O que fazer |
|---|---|---|
| "Não foi possível conectar à API" | backend desligado ou ainda subindo | espere o `Started` no terminal 1 |
| `rodar-backend.cmd` diz "Java 21 nao encontrado" | Temurin 21 não instalado | instale o Java 21 |
| `rodar-backend.cmd` diz que falta `application.properties` | config não criado | faça o passo 3 da primeira vez |
| Backend não conecta no Supabase (timeout) | rede bloqueia a porta 5432, ou o projeto pausou por inatividade | teste em outra rede; no painel do Supabase, clique em **Restore project** |
| `password authentication failed` | senha do banco errada | confira a linha `spring.datasource.password` |
| `Schema-validation: missing column` / `missing table` | alguém mudou uma entidade sem criar migração | crie o `V...sql` correspondente |
| `Validate failed: Migrations have failed validation` | alguém editou um `V...sql` que já tinha rodado | desfaça a edição e crie uma migração nova |
| "Configure HERE_API_KEY para calcular rotas" | sem chave HERE | preencha `here.api-key` e suba de novo |
| "Muitas tentativas erradas" | 5 senhas erradas seguidas | espere 15 minutos, ou peça ao administrador para redefinir |
| `npm run dev` não acha `package.json` | terminal na pasta errada | rode dentro de `tcc-mobifrota\frontend` |
