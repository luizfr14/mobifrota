# Cadastra dados FICTÍCIOS de demonstração no Mobi Frota, pela própria API (com as mesmas validações da tela
# e a geocodificação da HERE). Pode rodar mais de uma vez: o que já existe é mantido.
#
# Uso (com o backend rodando e a chave HERE configurada):
#   powershell -ExecutionPolicy Bypass -File .\dados-demo.ps1
#   powershell -ExecutionPolicy Bypass -File .\dados-demo.ps1 -Api https://SEU-SITE.onrender.com
#
# Nomes, CPFs, CNPJs e placas são inventados (LGPD). Os endereços são de ruas reais, porque a HERE
# precisa localizá-los para calcular rotas.
param([string]$Api = 'http://localhost:8080')

$ErrorActionPreference = 'Stop'
$Api = $Api.TrimEnd('/')
$script:falhas = 0

function Chamar($metodo, $caminho, $corpo) {
  $p = @{ Uri = "$Api$caminho"; Method = $metodo; Headers = @{ Authorization = "Bearer $script:token" }; UseBasicParsing = $true }
  if ($null -ne $corpo) {
    $p.Body = [Text.Encoding]::UTF8.GetBytes(($corpo | ConvertTo-Json -Depth 6 -Compress))
    $p.ContentType = 'application/json; charset=utf-8'
  }
  $r = Invoke-WebRequest @p
  $texto = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
  if ($texto) { $obj = $texto | ConvertFrom-Json; return $obj }  # via variável: listas voltam item a item
}

function Erro($e) {
  $resp = $e.Exception.Response
  if ($resp) { $sr = New-Object IO.StreamReader($resp.GetResponseStream(), [Text.Encoding]::UTF8); $t = $sr.ReadToEnd(); try { return ($t | ConvertFrom-Json).erro } catch { return $t } }
  return $e.Exception.Message
}

# Cria o registro se ainda não existir um com o mesmo valor no campo-chave. Devolve o registro.
function Garantir($rotulo, $caminho, $campo, $corpo) {
  $existentes = @(Chamar GET $caminho $null)
  $achado = $existentes | Where-Object { $_.$campo -eq $corpo.$campo } | Select-Object -First 1
  if ($achado) { Write-Host "  ja existe  $rotulo" -ForegroundColor DarkGray; return $achado }
  try {
    $novo = Chamar POST $caminho $corpo
    Write-Host "  criado     $rotulo" -ForegroundColor Green
    return $novo
  } catch {
    $script:falhas++
    Write-Host "  FALHOU     $rotulo -> $(Erro $_)" -ForegroundColor Red
    return $null
  }
}

function End($logradouro, $numero, $bairro, $cidade) {
  @{ logradouro = $logradouro; numero = $numero; bairro = $bairro; cidade = $cidade; uf = 'SP' }
}
function Ref($obj) { if ($obj) { @{ id = $obj.id } } else { $null } }
function Prazo($dias) { (Get-Date).AddDays($dias).ToString('yyyy-MM-dd') }

# --- Login do administrador ---
Write-Host "Mobi Frota - dados de demonstracao em $Api" -ForegroundColor Cyan
$email = Read-Host 'E-mail do administrador'
$seg = Read-Host 'Senha' -AsSecureString
$senha = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($seg))
try {
  $login = Invoke-RestMethod -Uri "$Api/api/auth/login" -Method POST -ContentType 'application/json' -UseBasicParsing `
    -Body (@{ email = $email; senha = $senha } | ConvertTo-Json)
  $script:token = $login.accessToken
} catch { Write-Host "Nao foi possivel entrar: $(Erro $_)" -ForegroundColor Red; exit 1 }
$senha = $null

# --- Centro de distribuição (só cadastra se ainda não houver) ---
Write-Host "Centro de distribuicao"
$cd = $null; try { $cd = Chamar GET '/api/centro-distribuicao' $null } catch { }
if ($cd) { Write-Host "  ja existe  $($cd.nome)" -ForegroundColor DarkGray }
else {
  try { $cd = Chamar PUT '/api/centro-distribuicao' @{ nome = 'CD Santos'; endereco = (End 'Avenida Senador Pinheiro Machado' '100' 'Vila Mathias' 'Santos') }; Write-Host "  criado     $($cd.nome)" -ForegroundColor Green }
  catch { $script:falhas++; Write-Host "  FALHOU     CD -> $(Erro $_)" -ForegroundColor Red }
}

# --- Tipos ---
Write-Host "Tipos de carroceria"
$bau   = Garantir 'Bau'         '/api/tipos-carroceria' nome @{ nome = 'Baú';         descricao = 'Fechada, para carga seca'; ativo = $true }
$sider = Garantir 'Sider'       '/api/tipos-carroceria' nome @{ nome = 'Sider';       descricao = 'Laterais de lona, carga paletizada'; ativo = $true }
$frio  = Garantir 'Refrigerada' '/api/tipos-carroceria' nome @{ nome = 'Refrigerada'; descricao = 'Baú com refrigeração'; ativo = $true }

Write-Host "Tipos de carga"
$seca = Garantir 'Carga seca geral' '/api/tipos-carga' nome @{ nome = 'Carga seca geral'; descricao = 'Mercadorias embaladas, sem risco especial'; permiteCompartilhamento = $true; ativo = $true; carroceriasCompativeis = @((Ref $bau), (Ref $sider)) }
$refr = Garantir 'Refrigerados'     '/api/tipos-carga' nome @{ nome = 'Refrigerados'; descricao = 'Alimentos que exigem frio'; permiteCompartilhamento = $true; ativo = $true; carroceriasCompativeis = @((Ref $frio)) }
$quim = Garantir 'Produto quimico'  '/api/tipos-carga' nome @{ nome = 'Produto químico corrosivo'; descricao = 'Classe 8 (NBR 14619): viaja sozinho'; permiteCompartilhamento = $false; ativo = $true; carroceriasCompativeis = @((Ref $bau)) }

# --- Frota ---
Write-Host "Caminhoes (com carroceria)"
function Caminhao($placa, $marca, $modelo, $tara, $pbt, $alt, $larg, $comp, $tipo, $cap, $pesoCarr, $cc, $lc, $ac) {
  $existe = @(Chamar GET '/api/caminhoes' $null) | Where-Object { $_.placa -eq $placa } | Select-Object -First 1
  if ($existe) { Write-Host "  ja existe  $placa" -ForegroundColor DarkGray; return $existe }
  $carr = Garantir "carroceria do $placa" '/api/carrocerias' id @{ tipoCarroceria = (Ref $tipo); capacidadePesoKg = $cap; pesoProprioKg = $pesoCarr; comprimentoCarroceria = $cc; larguraCarroceria = $lc; alturaCarroceria = $ac }
  Garantir $placa '/api/caminhoes' placa @{ placa = $placa; marca = $marca; modelo = $modelo; anoFabricacao = 2022; carroceria = (Ref $carr); taraKg = $tara; capacidadePesoKg = $pbt; consumoKmPorLitro = 3.5; alturaTotalM = $alt; larguraTotalM = $larg; comprimentoTotalM = $comp; ativo = $true }
}
$null = Caminhao 'MOB1A23' 'Mercedes-Benz' 'Atego 2430' 7500 23000 3.9 2.6 10.5 $bau   10000 1800 7.0 2.45 2.6
$null = Caminhao 'MOB2B34' 'Volkswagen' 'Constellation 24.280' 8000 23000 4.0 2.6 11.0 $sider 12000 2500 8.5 2.45 2.7
$null = Caminhao 'MOB3C45' 'Volkswagen' 'Delivery 11.180' 3500 10700 3.4 2.4 7.5 $frio  4500 2200 5.5 2.3 2.3

Write-Host "Motoristas"
$carlos = Garantir 'Carlos Almeida (CNH E)' '/api/motoristas' cpf @{ nome = 'Carlos Almeida'; cpf = '11111111111'; cnhNumero = '10000000001'; cnhCategoria = 'E'; cnhValidade = '2029-06-30'; telefone = '13900000001'; ativo = $true; disponivel = $true }
$null     = Garantir 'Marcos Lima (CNH D)'    '/api/motoristas' cpf @{ nome = 'Marcos Lima';    cpf = '22222222222'; cnhNumero = '10000000002'; cnhCategoria = 'D'; cnhValidade = '2028-03-31'; telefone = '13900000002'; ativo = $true; disponivel = $true }
$null     = Garantir 'Paulo Souza (CNH B)'    '/api/motoristas' cpf @{ nome = 'Paulo Souza';    cpf = '33333333333'; cnhNumero = '10000000003'; cnhCategoria = 'B'; cnhValidade = '2029-01-31'; telefone = '13900000003'; ativo = $true; disponivel = $true }

# --- Parceiros ---
Write-Host "Fornecedor e clientes"
$forn = Garantir 'Distribuidora Litoral' '/api/fornecedores' cnpj @{ razaoSocial = 'Distribuidora Litoral Ltda (ficticia)'; nomeFantasia = 'Distribuidora Litoral'; cnpj = '11111111000111'; endereco = (End 'Avenida Senador Feijó' '500' 'Vila Mathias' 'Santos'); ativo = $true }
$fatec = Garantir 'Cliente na Fatec'   '/api/clientes' documento @{ nome = 'Cliente Demonstração Fatec'; documento = '22222222000122'; endereco = (End 'Avenida Bartolomeu de Gusmão' '110' 'Ponta da Praia' 'Santos'); ativo = $true }
$merc  = Garantir 'Mercado Gonzaga'    '/api/clientes' documento @{ nome = 'Mercado Gonzaga (ficticio)'; documento = '33333333000133'; endereco = (End 'Avenida Ana Costa' '340' 'Gonzaga' 'Santos'); horarioAbertura = '07:00'; horarioFechamento = '18:00'; ativo = $true }
$pada  = Garantir 'Padaria Boqueirao'  '/api/clientes' documento @{ nome = 'Padaria Boqueirão (ficticia)'; documento = '44444444000144'; endereco = (End 'Avenida Conselheiro Nébias' '500' 'Boqueirão' 'Santos'); horarioAbertura = '05:00'; horarioFechamento = '11:00'; ativo = $true }
$sv    = Garantir 'Mercado Sao Vicente' '/api/clientes' documento @{ nome = 'Mercado São Vicente (ficticio)'; documento = '55555555000155'; endereco = (End 'Rua Frei Gaspar' '100' 'Centro' 'São Vicente'); ativo = $true }

# --- Cargas pendentes ---
Write-Host "Cargas"
function Carga($desc, $tipo, $cliente, $qtd, $c, $l, $a, $peso, $dias) {
  $null = Garantir $desc '/api/cargas' descricao @{ descricao = $desc; tipoCarga = (Ref $tipo); fornecedor = (Ref $forn); cliente = (Ref $cliente); quantidadeCaixas = $qtd; comprimentoCaixa = $c; larguraCaixa = $l; alturaCaixa = $a; pesoCaixaKg = $peso; prazoEntrega = (Prazo $dias) }
}
Carga 'Material escolar (entrega na Fatec)' $seca $fatec 10 0.5 0.4 0.4 15 5
Carga 'Cestas básicas'                      $seca $merc  40 0.6 0.4 0.3 25 5
Carga 'Bebidas'                             $seca $pada  60 0.4 0.3 0.3 18 6
Carga 'Iogurtes e laticínios'               $refr $sv    30 0.4 0.3 0.3 12 4
Carga 'Detergente concentrado (corrosivo)'  $quim $merc  20 0.4 0.4 0.4 20 7

# --- Acesso do motorista Carlos ao app ---
if ($carlos) {
  $letras = 'abcdefghjkmnpqrstuvwxyz23456789'.ToCharArray()
  $senhaMotorista = -join (1..12 | ForEach-Object { $letras | Get-Random })
  try {
    Chamar POST "/api/motoristas/$($carlos.id)/acesso" @{ usuario = 'carlos.almeida'; senha = $senhaMotorista } | Out-Null
    Write-Host "`nApp do motorista -> usuario: carlos.almeida  senha: $senhaMotorista" -ForegroundColor Yellow
    Write-Host "(anote; rodar o script de novo gera outra senha)" -ForegroundColor DarkGray
  } catch { $script:falhas++; Write-Host "  FALHOU     acesso do motorista -> $(Erro $_)" -ForegroundColor Red }
}

if ($script:falhas) { Write-Host "`n$($script:falhas) item(ns) falharam; veja as mensagens acima." -ForegroundColor Red }
else { Write-Host "`nPronto. Abra Viagens > Sugestoes para ver o agrupamento automatico." -ForegroundColor Cyan }
