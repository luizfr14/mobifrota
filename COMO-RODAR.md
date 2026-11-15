# Como rodar o Rota Certa

São **dois terminais abertos ao mesmo tempo**: um para o backend (Java) e outro para o frontend (tela).
O banco (PostgreSQL) precisa estar ligado.

## 0. Primeira vez num computador novo

1. Instale o **Java 21** (Eclipse Temurin), o **Node.js** (versão LTS) e o **PostgreSQL 17**.
   Não precisa trocar o Java padrão do computador: o backend usa o 21 só no terminal dele.
2. No PostgreSQL, crie um banco chamado `logistica`. Se a senha do usuário `postgres` não for
   `postgres123`, rode também `$env:DB_PASSWORD = "sua_senha"` antes de subir o backend.
3. Clone o repositório e instale as dependências da tela:
   ```powershell
   git clone https://github.com/USUARIO/REPOSITORIO.git
   cd REPOSITORIO\frontend
   npm install
   ```
4. (Opcional, para usar o atalho) copie `config\application.properties.example` para
   `config\application.properties` e preencha. Esse arquivo **não vai para o GitHub**.

As tabelas do banco são criadas sozinhas (pelo Flyway) quando o backend sobe pela primeira vez.

### Banco compartilhado do grupo (Supabase)

Para todos verem os mesmos dados, em vez do PostgreSQL local:

1. Peça a um colega, **por mensagem privada**, o host, o usuário e a senha do banco do Supabase.
2. Preencha as três linhas `spring.datasource.*` em `config\application.properties`
   (o modelo está em `config\application.properties.example`) e suba o backend pelo `rodar-backend.cmd`.

Nesse caso, você não precisa instalar o PostgreSQL. A senha do banco dá acesso total aos dados:
nunca a coloque no código, no GitHub ou em grupo aberto.

## Mudou uma entidade (`model/`)? Crie uma migração

O backend **não altera mais o banco sozinho**: ele só confere se as tabelas batem com as entidades.
Se você criar ou alterar um campo, uma tabela ou um valor de enum:

1. Crie um arquivo novo em `src/main/resources/db/migration`, com o próximo número:
   `V3__descricao_curta.sql`, `V4__...` e assim por diante.
2. Escreva nele o SQL da mudança (ex.: `ALTER TABLE caminhao ADD COLUMN eixos integer;`).
3. **Nunca edite um `V...sql` que já foi para o GitHub.** Para corrigir, crie outro.

Ao subir, o backend aplica sozinho as migrações que faltam, inclusive no banco do Supabase.
Valores novos de enum também precisam de migração (veja `V2__status_encerrada.sql` como exemplo).

Nos comandos abaixo, `PASTA_DO_PROJETO` é a pasta onde você clonou (a que tem o `pom.xml`).
Confira também a versão exata do Java em `C:\Program Files\Eclipse Adoptium\`.

> ⚠️ **Não escreva a chave HERE neste arquivo.** Ele pode ir para o GitHub ou para um zip.
> Onde aparece `SUA_CHAVE_HERE`, cole a chave só na hora de rodar, no terminal.

---

## 1. Backend — terminal 1

Abra um PowerShell e cole (trocando `SUA_CHAVE_HERE` e o endereço do CD pelos valores reais):

```powershell
cd PASTA_DO_PROJETO
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
$env:TMS_ADMIN_API_KEY = "minha-chave-123"
$env:HERE_API_KEY = "SUA_CHAVE_HERE"
$env:TMS_DEPOT_ADDRESS = "Rua Real do CD, 123, Bairro, Cidade, UF"
.\mvnw.cmd spring-boot:run
```

Está pronto quando aparecer: `Started LogisticaApplication`.
**Deixe esse terminal aberto.**

- `TMS_ADMIN_API_KEY` é a chave de instalação (só serve para criar o 1º administrador num banco vazio).
  `minha-chave-123` serve só para testar localmente; no servidor publicado use uma chave longa e aleatória.
- `TMS_DEPOT_ADDRESS` precisa ser um **endereço real e completo** (de onde os caminhões saem e para onde voltam). Endereço inventado gera rota absurda.
- As linhas `$env:` valem só para aquele terminal. Abriu um terminal novo, cole tudo de novo.

## 2. Frontend — terminal 2

Abra **outro** PowerShell e cole:

```powershell
cd PASTA_DO_PROJETO\frontend
npm run dev
```

Está pronto quando aparecer: `Local: http://localhost:5173/`.

## 3. Usar

Abra **http://localhost:5173** no navegador.

| Quem | Aba no login | O que digitar |
|---|---|---|
| Logística | Logística | seu **e-mail e senha** (cada pessoa tem o seu login) |
| Motorista | Motorista | usuário e senha criados em **Motoristas → ícone de chave 🔑** |

**Primeiríssimo acesso (banco sem nenhum usuário):** a tela de login mostra "Crie o administrador".
Preencha a **chave de instalação** (o valor de `TMS_ADMIN_API_KEY`), seu nome, e-mail e senha.
Depois disso essa tela não aparece mais. Novos usuários são criados pelo administrador em
**Configurações → Usuários**.

Para usar logística e motorista ao mesmo tempo, abra o motorista em **outra aba** (cada aba tem sua própria sessão).

## 4. Desligar

Em cada terminal: **Ctrl + C**.
Se perguntar `Deseja finalizar o arquivo em lotes (S/N)?`, digite **S** e Enter.

---

## Atalho (opcional): sem digitar comandos

1. Abra `config\application.properties` (se não existir, copie de `config\application.properties.example`),
   cole a chave HERE e o endereço do CD e **apague o `#`** do começo dessas duas linhas.
2. Depois, é só dar dois cliques em:
   - `rodar-backend.cmd`
   - `rodar-frontend.cmd`

O `config\application.properties` está no `.gitignore` (só o `.example`, sem segredos, vai para o GitHub).
Mesmo assim, **não mande essa pasta em zip** para ninguém.

---

## Deu problema?

| Sintoma | Causa provável | O que fazer |
|---|---|---|
| Tela de login diz "Não foi possível conectar à API" | backend desligado ou ainda subindo | confira o terminal 1 e espere o `Started` |
| "Chave de instalação incorreta" (primeiro acesso) | digitou diferente de `TMS_ADMIN_API_KEY` | digite à mão o mesmo valor usado ao subir o backend |
| "Muitas tentativas erradas" | 5 senhas erradas seguidas | espere 15 minutos, ou peça a um administrador para redefinir a senha |
| Esqueci a senha do único administrador | — | não há recuperação por e-mail ainda; peça ajuda (exige mexer no banco) |
| "Configure HERE_API_KEY para calcular rotas" | backend subiu sem a chave | pare (Ctrl + C) e suba de novo com a linha `$env:HERE_API_KEY` |
| `java` reclama de versão | `JAVA_HOME` não foi definido nesse terminal | cole de novo a linha do `JAVA_HOME` antes do `mvnw` |
| Backend não conecta no banco | PostgreSQL parado | PowerShell **como administrador**: `Start-Service postgresql-x64-17` |
| `npm run dev` diz que não acha `package.json` | terminal na pasta errada | confira o `cd ...\logistica\frontend` |
| `Schema-validation: missing column` (ou `missing table`) | alguém mudou uma entidade sem criar migração | crie o `V...sql` correspondente (veja "Mudou uma entidade?") |
| `Validate failed: Migrations have failed validation` | alguém editou um `V...sql` que já tinha rodado | desfaça a edição e crie uma migração nova |
| Backend não conecta no Supabase (timeout) | rede bloqueia a porta 5432, ou o projeto foi pausado por inatividade | teste em outra rede; no painel do Supabase, clique em **Restore project** |
