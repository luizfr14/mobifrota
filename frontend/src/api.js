// Em desenvolvimento (npm run dev) a API fica no backend local. No site publicado, a tela e a API
// estão no mesmo endereço, então as chamadas são relativas ("/api/...").
const API_URL = (import.meta.env.VITE_API_URL ?? (import.meta.env.DEV ? 'http://localhost:8080' : '')).replace(/\/$/, '');

/** Chamada à API. `token` = sessão da logística ou do motorista (Bearer). */
export async function api(path, { token, ...options } = {}) {
  const headers = new Headers(options.headers || {});
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json');
  const method = (options.method || 'GET').toUpperCase();
  const started = performance.now();
  let response;
  try {
    response = await fetch(`${API_URL}${path}`, { ...options, headers });
  } catch (e) {
    console.error(`[API] ${method} ${path} → sem resposta (backend desligado ou bloqueado por CORS)`, e);
    throw new Error(import.meta.env.DEV
      ? 'Não foi possível falar com o servidor. Confira se o backend está ligado (terminal 1, "Started LogisticaApplication").'
      : 'Não foi possível falar com o servidor. Confira sua internet e tente de novo em instantes.');
  }
  if (response.status === 204) return null;
  const type = response.headers.get('content-type') || '';
  const body = type.includes('application/json') ? await response.json().catch(() => null) : await response.text();
  if (!response.ok) {
    // Só a mensagem que o sistema escreveu (JSON "erro") vai para a tela. Texto técnico do servidor fica só no console.
    const message = body && typeof body === 'object' ? body.erro : null;
    // Log legível para depuração. O corpo enviado NÃO é registrado: pode conter senha, assinatura ou dados pessoais.
    console.warn(`[API] ${method} ${path} → ${response.status} em ${Math.round(performance.now() - started)} ms\nMotivo: ${message || (typeof body === 'string' && body) || body?.message || '(sem mensagem do servidor)'}`);
    if (response.status === 401 && token) throw new Error('Sua sessão expirou ou foi encerrada. Entre novamente.');
    throw new Error(message || mensagemPadrao(response.status));
  }
  return body;
}

/** Texto simples para quando o servidor não explica o erro. */
function mensagemPadrao(status) {
  if (status === 400) return 'Alguma informação está faltando ou inválida. Confira os campos e tente de novo.';
  if (status === 401) return 'E-mail ou senha incorretos.';
  if (status === 403) return 'O servidor recusou o pedido. Atualize a página (F5) e tente de novo; se continuar, avise o administrador.';
  if (status === 404) return 'Não encontramos o que você pediu. Atualize a página e tente de novo.';
  if (status === 413) return 'O arquivo é grande demais.';
  if (status === 429) return 'Muitas tentativas em pouco tempo. Espere alguns minutos e tente de novo.';
  if (status >= 500) return 'O servidor teve um problema. Tente de novo em instantes.';
  return 'Não foi possível concluir a operação. Tente de novo.';
}

/** Baixa um arquivo protegido (ex.: assinatura do comprovante) e devolve uma URL local para <img>. */
export async function apiBlobUrl(path, { token } = {}) {
  const response = await fetch(`${API_URL}${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  if (!response.ok) throw new Error(`Não foi possível carregar o arquivo (${response.status}).`);
  return URL.createObjectURL(await response.blob());
}

export { API_URL };
