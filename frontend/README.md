# Interface Rota Certa

Frontend React + Vite para as visões logística e motorista.

## Executar em desenvolvimento

1. Inicie o PostgreSQL e configure `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` conforme o backend.
2. Configure uma chave logística no PowerShell e inicie a API na pasta do projeto:

   ```powershell
   $env:TMS_ADMIN_API_KEY = "uma-chave-local"
   .\mvnw.cmd spring-boot:run
   ```

3. Em outro terminal, entre nesta pasta, instale as dependências e inicie o Vite:

   ```powershell
   npm install
   npm run dev
   ```

4. Abra `http://localhost:5173`. A tela logística pede `TMS_ADMIN_API_KEY`. Para a tela do motorista, primeiro cadastre o motorista e provisione o usuário e senha pela área de cadastros.

`VITE_API_URL` altera o endereço da API (padrão `http://localhost:8080`). A API permite, por padrão, os origens locais `localhost:5173` e `127.0.0.1:5173`; para outros hosts, configure `TMS_CORS_ALLOWED_ORIGINS` com uma lista separada por vírgulas.

O compartilhamento GPS exige permissão de localização do navegador e uma origem segura (localhost ou HTTPS). O mapa usa os tiles públicos do OpenStreetMap.
