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
    throw new Error(`Não foi possível conectar à API em ${API_URL || window.location.origin}. Verifique se o backend está em execução.`);
  }
  if (response.status === 204) return null;
  const type = response.headers.get('content-type') || '';
  const body = type.includes('application/json') ? await response.json() : await response.text();
  if (!response.ok) {
    const message = typeof body === 'object' ? body?.erro || body?.message : body;
    // Log legível para depuração. O corpo enviado NÃO é registrado: pode conter senha, assinatura ou dados pessoais.
    console.warn(`[API] ${method} ${path} → ${response.status} em ${Math.round(performance.now() - started)} ms\nMotivo: ${message || '(sem mensagem do servidor)'}`);
    if (response.status === 401 && token) throw new Error('Sua sessão expirou ou foi encerrada. Entre novamente.');
    throw new Error(message || `Falha na operação (${response.status}).`);
  }
  return body;
}

/** Baixa um arquivo protegido (ex.: assinatura do comprovante) e devolve uma URL local para <img>. */
export async function apiBlobUrl(path, { token } = {}) {
  const response = await fetch(`${API_URL}${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  if (!response.ok) throw new Error(`Não foi possível carregar o arquivo (${response.status}).`);
  return URL.createObjectURL(await response.blob());
}

export { API_URL };
