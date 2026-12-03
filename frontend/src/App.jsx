import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { MapContainer, Marker, Polyline, TileLayer, Tooltip, useMap } from 'react-leaflet';
import L from 'leaflet';
import { decode as decodePolyline } from '@here/flexpolyline';
import {
  Activity, AlertCircle, ArrowRight, Boxes, Building2,
  Check, CheckCircle2, ChevronDown, ChevronRight, ClipboardCheck, Clock3,
  KeyRound, LayoutDashboard, LogOut, MapPin, Menu, Navigation,
  Package, Pencil, Plus, RefreshCw, Route, Search, Settings2, ShieldCheck, Trash2, Truck, UserRound,
  Users, Warehouse, X, BarChart3, Sparkles, Link2, Camera, Eraser, Leaf, Info, Table2,
} from 'lucide-react';
import { api, apiBlobUrl } from './api';

const STATUS_LABEL = {
  PENDENTE: 'Pendente', ALOCADA: 'Planejada', CARREGADA: 'Carregada', EM_TRANSITO: 'Em trânsito',
  ENTREGUE: 'Entregue', CONCLUIDA: 'Concluída', CANCELADA: 'Cancelada', DISPONIVEL: 'Disponível',
  RESERVADO: 'Reservado', EM_VIAGEM: 'Em viagem', MANUTENCAO: 'Manutenção', INATIVO: 'Inativo', ENCERRADA: 'Encerrada',
};
const STATUS_TONE = {
  PENDENTE: 'amber', ALOCADA: 'gray', CARREGADA: 'violet', EM_TRANSITO: 'blue',
  ENTREGUE: 'green', CONCLUIDA: 'green', CANCELADA: 'gray', DISPONIVEL: 'green',
  RESERVADO: 'amber', EM_VIAGEM: 'blue', MANUTENCAO: 'red', INATIVO: 'gray', ENCERRADA: 'red',
};
const pretty = value => STATUS_LABEL[value] || value || '—';
// Datas "AAAA-MM-DD" (sem hora) são lidas como dia local; new Date('2026-12-20') seria meia-noite UTC = 19/12 no Brasil.
const parseDate = value => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : new Date(value);
const brDate = value => value ? parseDate(value).toLocaleDateString('pt-BR') : '—';
const todayIso = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
const tripCode = id => `V-${String(id).padStart(4, '0')}`;
const truckBodyLabel = body => body ? `${body.tipoCarroceria?.nome || 'Carroceria'} · ${brNumber(body.comprimentoCarroceria)} × ${brNumber(body.larguraCarroceria)} × ${brNumber(body.alturaCarroceria)} m · ${brNumber(body.capacidadePesoKg)} kg` : '—';
const CNH_OK_CAMINHAO = ['C', 'D', 'E'];
const brDateTime = value => value ? new Date(value).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—';
const brNumber = value => value == null ? '—' : Number(value).toLocaleString('pt-BR', { maximumFractionDigits: 1 });
const deepGet = (object, path) => path.split('.').reduce((v, key) => v?.[key], object);
const deepSet = (object, path, value) => {
  const keys = path.split('.'); let current = object;
  keys.slice(0, -1).forEach(key => { current[key] ||= {}; current = current[key]; });
  current[keys.at(-1)] = value;
};

function StatusBadge({ value }) {
  return <span className={`status-badge tone-${STATUS_TONE[value] || 'gray'}`}><i />{pretty(value)}</span>;
}

function LoginScreen({ onLogin }) {
  const [mode, setMode] = useState('logistica');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [setup, setSetup] = useState(false); // banco sem usuários: criar o primeiro administrador
  const [form, setForm] = useState({ email: '', senha: '', usuario: '', nome: '', confirmar: '', chave: '' });
  const set = field => e => setForm(f => ({ ...f, [field]: e.target.value }));
  useEffect(() => { api('/api/auth/status').then(s => setSetup(Boolean(s?.setupNecessario))).catch(() => {}); }, []);
  const toLogisticsSession = s => ({ mode: 'logistica', token: s.accessToken, expiresAt: s.expiraEm, nome: s.nome, email: s.email, perfil: s.perfil });
  async function submit(event) {
    event.preventDefault(); setBusy(true); setError('');
    try {
      if (mode === 'logistica' && setup) {
        if (form.senha !== form.confirmar) throw new Error('As senhas não conferem.');
        const s = await api('/api/auth/setup', { method: 'POST', body: JSON.stringify({ chaveInstalacao: form.chave, nome: form.nome, email: form.email, senha: form.senha }) });
        onLogin(toLogisticsSession(s));
      } else if (mode === 'logistica') {
        const s = await api('/api/auth/login', { method: 'POST', body: JSON.stringify({ email: form.email, senha: form.senha }) });
        onLogin(toLogisticsSession(s));
      } else {
        const s = await api('/api/motoristas/login', { method: 'POST', body: JSON.stringify({ usuario: form.usuario, senha: form.senha }) });
        onLogin({ mode: 'motorista', token: s.accessToken, expiresAt: s.expiraEm });
      }
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }
  const firstAccess = mode === 'logistica' && setup;
  return <main className="auth-page">
    <div className="auth-brand"><Brand tagline="Gestão de frotas rodoviárias" /></div>
    <section className="auth-card">
      {firstAccess ? <><p className="eyebrow">PRIMEIRO ACESSO</p><h1>Crie o<br /><span>administrador.</span></h1><p className="auth-copy">Ainda não há usuários. Use a chave de instalação configurada no servidor (tms.admin-api-key) para criar a primeira conta de administrador. Depois disso, esta tela não aparece mais.</p></>
        : <><p className="eyebrow">PLATAFORMA TMS</p><h1>Bem-vindo à<br /><span>operação.</span></h1><p className="auth-copy">Acesse sua área de trabalho para organizar entregas com clareza e controle.</p></>}
      <div className="auth-tabs"><button className={mode === 'logistica' ? 'selected' : ''} onClick={() => { setMode('logistica'); setError(''); }}>Logística</button><button className={mode === 'motorista' ? 'selected' : ''} onClick={() => { setMode('motorista'); setError(''); }}>Motorista</button></div>
      <form onSubmit={submit} className="form-stack">
        {firstAccess && <>
          <Field label="Chave de instalação" icon={KeyRound}><input required type="password" value={form.chave} onChange={set('chave')} autoComplete="off" /></Field>
          <Field label="Seu nome" icon={UserRound}><input required maxLength={120} value={form.nome} onChange={set('nome')} autoComplete="name" /></Field>
        </>}
        {mode === 'logistica' ? <>
          <Field label="E-mail" icon={UserRound}><input required type="email" value={form.email} onChange={set('email')} placeholder="voce@empresa.com" autoComplete={firstAccess ? 'email' : 'username'} /></Field>
          <Field label="Senha" icon={KeyRound} hint={firstAccess ? 'Mínimo de 10 caracteres.' : undefined}><input required type="password" minLength={firstAccess ? 10 : undefined} value={form.senha} onChange={set('senha')} autoComplete={firstAccess ? 'new-password' : 'current-password'} /></Field>
          {firstAccess && <Field label="Confirme a senha" icon={KeyRound}><input required type="password" value={form.confirmar} onChange={set('confirmar')} autoComplete="new-password" /></Field>}
        </> : <>
          <Field label="Usuário" icon={UserRound}><input required value={form.usuario} onChange={set('usuario')} placeholder="Seu usuário" autoComplete="username" /></Field>
          <Field label="Senha" icon={KeyRound}><input required type="password" value={form.senha} onChange={set('senha')} placeholder="Sua senha" autoComplete="current-password" /></Field>
        </>}
        {error && <div className="inline-error"><AlertCircle size={16} />{error}</div>}
        <button className="button primary full" disabled={busy}>{busy ? <span className="spinner" /> : <>{firstAccess ? 'Criar administrador e entrar' : `Entrar na ${mode === 'logistica' ? 'logística' : 'viagem'}`} <ArrowRight size={17} /></>}</button>
      </form>
      <div className="auth-hint"><ShieldCheck size={16} /> {mode === 'logistica' ? 'Acesso individual: cada ação fica registrada com o seu nome.' : 'Usuário e senha fornecidos pela logística.'}</div>
    </section>
    <footer className="auth-footer">© 2026 Mobi Frota <span>·</span> Gestão que move</footer>
  </main>;
}

/**
 * Campo de formulário. Com um único controle usa <label>. Em grupos (assinatura, foto, lista de opções) use `group`:
 * dentro de um <label> o navegador repassa o clique ao primeiro botão interno (a assinatura se apagava ao soltar o mouse).
 */
function Field({ label, icon: Icon, children, hint, wide = false, group = false }) {
  const Tag = group ? 'div' : 'label';
  return <Tag className={`field ${wide ? 'wide' : ''}`} {...(group ? { role: 'group', 'aria-label': label } : {})}><span>{label}</span><div className={Icon ? 'input-icon-wrap' : ''}>{Icon && <Icon size={16} />}{children}</div>{hint && <small>{hint}</small>}</Tag>;
}

function App() {
  const [session, setSession] = useState(() => {
    try { return JSON.parse(sessionStorage.getItem('tms-session') || 'null'); } catch { return null; }
  });
  function login(next) { sessionStorage.setItem('tms-session', JSON.stringify(next)); setSession(next); }
  function logout() { sessionStorage.removeItem('tms-session'); setSession(null); }
  // Página pública de rastreio (link enviado ao destinatário): não exige login.
  const tracking = window.location.pathname.match(/^\/rastreio\/([A-Za-z0-9_-]{16,32})\/?$/);
  if (tracking) return <PublicTracking code={tracking[1]} />;
  if (!session) return <LoginScreen onLogin={login} />;
  return session.mode === 'motorista' ? <DriverApp session={session} onLogout={logout} /> : <LogisticsApp session={session} onLogout={logout} />;
}

const NAV_SECTIONS = ['OPERAÇÃO', 'FROTA', 'PARCEIROS', 'CONFIGURAÇÕES'];
const NAV_ITEMS = [
  { id: 'inicio', label: 'Visão geral', icon: LayoutDashboard, section: 'OPERAÇÃO' },
  { id: 'viagens', label: 'Viagens', icon: Route, section: 'OPERAÇÃO' },
  { id: 'cargas', label: 'Cargas', icon: Package, section: 'OPERAÇÃO' },
  { id: 'indicadores', label: 'Indicadores', icon: BarChart3, section: 'OPERAÇÃO' },
  { id: 'caminhoes', label: 'Caminhões', icon: Truck, section: 'FROTA' },
  { id: 'carrocerias', label: 'Carrocerias', icon: Boxes, section: 'FROTA' },
  { id: 'motoristas', label: 'Motoristas', icon: Users, section: 'FROTA' },
  { id: 'clientes', label: 'Clientes', icon: Building2, section: 'PARCEIROS' },
  { id: 'fornecedores', label: 'Fornecedores', icon: Warehouse, section: 'PARCEIROS' },
  { id: 'centro', label: 'Centro de distribuição', icon: MapPin, section: 'CONFIGURAÇÕES' },
  { id: 'tipos-carga', label: 'Tipos de carga', icon: Package, section: 'CONFIGURAÇÕES' },
  { id: 'tipos-carroceria', label: 'Tipos de carroceria', icon: Settings2, section: 'CONFIGURAÇÕES' },
  { id: 'usuarios', label: 'Usuários', icon: ShieldCheck, section: 'CONFIGURAÇÕES', adminOnly: true },
];

function LogisticsApp({ session, onLogout }) {
  const [page, setPage] = useState('inicio');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState(null);
  const [drawer, setDrawer] = useState(false);
  const [selectedTrip, setSelectedTrip] = useState(null);
  const [plannerRequested, setPlannerRequested] = useState(false);
  const [data, setData] = useState({});
  const showNotice = (message, kind = 'success') => { setNotice({ message, kind }); window.setTimeout(() => setNotice(null), 5000); };
  const refresh = useCallback(async (quiet = false) => {
    if (!quiet) setBusy(true);
    try {
      const paths = ['viagens', 'cargas/pendentes', 'motoristas/acessos', 'cargas', 'caminhoes', 'motoristas', 'clientes', 'fornecedores', 'carrocerias', 'tipos-carga', 'tipos-carroceria', 'centro-distribuicao'];
      const values = await Promise.all(paths.map(path => api(`/api/${path}`, { token: session.token })));
      const next = Object.fromEntries(paths.map((path, i) => [path.replaceAll('/', '_'), values[i]]));
      // O CD é um registro único (204 = ainda não cadastrado); vira lista para o checklist de configuração.
      next['centro-distribuicao'] = next['centro-distribuicao'] ? [next['centro-distribuicao']] : [];
      setData(next);
    } catch (e) { showNotice(e.message, 'error'); if (/sessão|credenciais/i.test(e.message)) onLogout(); }
    finally { setBusy(false); }
  }, [session.token]);
  useEffect(() => { refresh(); }, [refresh]);
  const common = { session, data, refresh: () => refresh(true), showNotice };
  const isAdmin = session.perfil === 'ADMIN';
  const initials = (session.nome || '?').split(/\s+/).filter(Boolean).slice(0, 2).map(p => p[0].toUpperCase()).join('');
  async function logout() { try { await api('/api/auth/logout', { token: session.token, method: 'POST' }); } catch { /* encerra a sessão local mesmo assim */ } onLogout(); }
  const go = id => { setPage(id); setDrawer(false); };
  const openPlanner = () => { setPlannerRequested(true); go('viagens'); };
  const pendingLoads = (data.cargas_pendentes || []).length;
  const tripsInTransit = (data.viagens || []).filter(v => v.status === 'EM_TRANSITO').length;
  return <div className="app-shell">
    <aside className={`sidebar ${drawer ? 'open' : ''}`}>
      <div className="side-brand"><Brand dark /><button className="icon-button mobile-only" aria-label="Fechar menu" onClick={() => setDrawer(false)}><X size={18} /></button></div>
      {NAV_SECTIONS.map(section => <nav className="side-nav" key={section}><p>{section}</p>{NAV_ITEMS.filter(item => item.section === section && (!item.adminOnly || isAdmin)).map(item => {
        const Icon = item.icon;
        const count = item.id === 'viagens' ? tripsInTransit : item.id === 'cargas' ? pendingLoads : 0;
        return <button key={item.id} className={page === item.id ? 'active' : ''} onClick={() => go(item.id)}><Icon size={18} /><span>{item.label}</span>{count > 0 && <b className="nav-count" title={item.id === 'viagens' ? 'Viagens em trânsito' : 'Cargas aguardando viagem'}>{count}</b>}</button>;
      })}</nav>)}
      <div className="sidebar-bottom"><div className="profile-row"><div className="avatar admin-avatar">{initials}</div><span><b>{session.nome}</b><small>{isAdmin ? 'Administrador' : 'Operador'}</small></span><button className="icon-button small" title="Sair" aria-label="Sair" onClick={logout}><LogOut size={16} /></button></div></div>
    </aside>
    {drawer && <button className="scrim" aria-label="Fechar navegação" onClick={() => setDrawer(false)} />}
    <main className="main-area">
      <header className="topbar"><button className="icon-button mobile-only" aria-label="Abrir menu" onClick={() => setDrawer(true)}><Menu size={20} /></button><div className="breadcrumbs"><span>Mobi Frota</span><ChevronRight size={15} /><b>{NAV_ITEMS.find(i => i.id === page)?.label || 'Operação'}</b></div><div className="top-actions"><button className="button secondary compact" title="Recarregar os dados do servidor" disabled={busy} onClick={() => refresh()}><RefreshCw size={15} className={busy ? 'spin' : ''} /> Atualizar</button></div></header>
      <div className="page-content">
        {page === 'inicio' && <Overview data={data} go={go} openPlanner={openPlanner} onSelectTrip={id => { setSelectedTrip(id); go('viagens'); }} />}
        {page === 'viagens' && <TripPage {...common} selectedTrip={selectedTrip} setSelectedTrip={setSelectedTrip} plannerRequested={plannerRequested} clearPlannerRequest={() => setPlannerRequested(false)} />}
        {page === 'indicadores' && <IndicatorsPage session={session} showNotice={showNotice} />}
        {page === 'centro' && <CentroPage {...common} isAdmin={isAdmin} />}
        {CRUD_CONFIG[page] && (!CRUD_CONFIG[page].adminOnly || isAdmin) && <CrudPage key={page} {...common} config={CRUD_CONFIG[page]} />}
      </div>
    </main>
    {notice && <div className={`toast ${notice.kind}`}><span>{notice.kind === 'error' ? <AlertCircle size={18} /> : <CheckCircle2 size={18} />}</span>{notice.message}<button onClick={() => setNotice(null)}><X size={16} /></button></div>}
  </div>;
}

/** Logo oficial (frontend/public). Versão "escuro" = traço branco, para o menu preto. */
function Brand({ tagline, dark }) {
  return <span className="brand"><span className="brand-logo"><img src={dark ? '/mobifrota-logo-escuro.svg' : '/mobifrota-logo-claro.svg'} alt="Mobi Frota" /></span>{tagline && <small>{tagline}</small>}</span>;
}

function PageHeader({ kicker, title, description, action }) {
  return <div className="page-header"><div><p className="eyebrow">{kicker}</p><h1>{title}</h1><p className="page-description">{description}</p></div>{action}</div>;
}

/** Centro de distribuição: dado da empresa, igual para todos. Só o administrador edita; o endereço é conferido na HERE. */
function CentroPage({ session, data, refresh, showNotice, isAdmin }) {
  const atual = (data['centro-distribuicao'] || [])[0];
  const vazio = { nome: '', endereco: { cep: '', logradouro: '', numero: '', complemento: '', bairro: '', cidade: '', uf: '' } };
  const [form, setForm] = useState(() => atual ? structuredClone(atual) : vazio);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => { if (atual) setForm(structuredClone(atual)); }, [atual?.id, atual?.atualizadoEm]);
  const setEnd = (campo, valor) => setForm(f => ({ ...f, endereco: { ...f.endereco, [campo]: valor } }));
  async function submit(e) {
    e.preventDefault(); setBusy(true); setError('');
    const end = { ...form.endereco, cep: (form.endereco.cep || '').replace(/\D/g, '') || null, uf: (form.endereco.uf || '').toUpperCase() };
    try {
      await api('/api/centro-distribuicao', { token: session.token, method: 'PUT', body: JSON.stringify({ nome: form.nome, endereco: end }) });
      showNotice('Centro de distribuição salvo. As próximas viagens já saem deste endereço.');
      await refresh();
    } catch (err) { setError(err.message); }
    finally { setBusy(false); }
  }
  return <div className="page-stack">
    <PageHeader kicker="CONFIGURAÇÕES" title="Centro de distribuição" description="De onde os caminhões saem e para onde voltam. Vale para todos os usuários e todas as viagens planejadas a partir de agora." />
    <section className="panel">
      {!atual && <div className="inline-error form-error"><AlertCircle size={16} />Nenhum CD cadastrado: não é possível planejar viagens até {isAdmin ? 'você cadastrar' : 'um administrador cadastrar'} o endereço.</div>}
      {atual?.atualizadoEm && <p className="muted">Última alteração: {new Date(atual.atualizadoEm).toLocaleString('pt-BR')}{atual.atualizadoPor ? ` por ${atual.atualizadoPor}` : ''}.</p>}
      <form className="entity-form" onSubmit={submit}>
        <Field label="Nome" wide><input required maxLength={100} disabled={!isAdmin} placeholder="Ex.: CD Campinas" value={form.nome || ''} onChange={e => setForm(f => ({ ...f, nome: e.target.value }))} /></Field>
        {addrFields.map(field => { const campo = field.name.replace('endereco.', ''); return <Field key={field.name} label={field.label}><input required={field.required} maxLength={field.maxLength} disabled={!isAdmin} placeholder={field.placeholder} value={form.endereco?.[campo] ?? ''} onChange={e => setEnd(campo, e.target.value)} /></Field>; })}
        {error && <div className="inline-error form-error"><AlertCircle size={16} />{error}</div>}
        {isAdmin ? <div className="modal-footer"><button className="button primary" disabled={busy}>{busy ? <span className="spinner" /> : <><Check size={16} /> Salvar</>}</button></div>
          : <p className="muted">Somente administradores podem alterar o centro de distribuição.</p>}
      </form>
    </section>
  </div>;
}

const SETUP_STEPS = [
  { page: 'centro', key: 'centro-distribuicao', title: 'Centro de distribuição', text: 'De onde os caminhões saem e voltam.' },
  { page: 'tipos-carroceria', key: 'tipos-carroceria', title: 'Tipos de carroceria', text: 'Ex.: baú, sider, refrigerada.' },
  { page: 'carrocerias', key: 'carrocerias', title: 'Carrocerias', text: 'Dimensões e capacidade útil.' },
  { page: 'caminhoes', key: 'caminhoes', title: 'Caminhões', text: 'Placa, PBT e carroceria instalada.' },
  { page: 'motoristas', key: 'motoristas', title: 'Motoristas', text: 'CNH C, D ou E e acesso ao app.' },
  { page: 'tipos-carga', key: 'tipos-carga', title: 'Tipos de carga', text: 'Regras de compatibilidade.' },
  { page: 'fornecedores', key: 'fornecedores', title: 'Fornecedores', text: 'Locais de coleta.' },
  { page: 'clientes', key: 'clientes', title: 'Clientes', text: 'Destinatários das entregas.' },
  { page: 'cargas', key: 'cargas', title: 'Cargas', text: 'O que precisa ser entregue.' },
];

function greeting() {
  const hour = new Date().getHours();
  return hour < 12 ? 'Bom dia' : hour < 18 ? 'Boa tarde' : 'Boa noite';
}

function Overview({ data, go, openPlanner, onSelectTrip }) {
  const trips = data.viagens || []; const pending = data.cargas_pendentes || [];
  const onRoad = trips.filter(t => t.status === 'EM_TRANSITO');
  const toDispatch = trips.filter(t => t.status === 'ALOCADA');
  const trucksAvailable = (data.caminhoes || []).filter(t => t.status === 'DISPONIVEL' && t.ativo).length;
  const driversAvailable = (data.motoristas || []).filter(m => m.disponivel && m.ativo && CNH_OK_CAMINHAO.includes(m.cnhCategoria) && m.cnhValidade >= todayIso()).length;
  const setupDone = SETUP_STEPS.filter(step => (data[step.key] || []).length > 0).length;
  const today = new Date().toLocaleDateString('pt-BR', { weekday: 'long', day: 'numeric', month: 'long' });
  const urgent = [...pending].filter(c => c.prazoEntrega).sort((a, b) => a.prazoEntrega.localeCompare(b.prazoEntrega)).slice(0, 5);
  const daysLeft = date => Math.round((parseDate(date) - parseDate(todayIso())) / 86400000);
  return <div className="page-stack">
    <PageHeader kicker={today.toUpperCase()} title={`${greeting()}, equipe.`} description="O que está acontecendo na operação agora." action={<button className="button primary" onClick={openPlanner} disabled={!pending.length} title={pending.length ? '' : 'Cadastre cargas para planejar uma viagem'}><Plus size={17} /> Planejar viagem</button>} />
    <div className="metric-grid">
      <MetricCard title="Em trânsito" value={onRoad.length} hint="Viagens na rua agora" icon={Navigation} color="blue" onClick={() => go('viagens')} />
      <MetricCard title="Cargas aguardando" value={pending.length} hint="Sem viagem definida" icon={Package} color="amber" onClick={() => go('cargas')} />
      <MetricCard title="Para despachar" value={toDispatch.length} hint="Planejadas, ainda no CD" icon={ClipboardCheck} color="violet" onClick={() => go('viagens')} />
      <MetricCard title="Frota pronta" value={`${trucksAvailable} / ${driversAvailable}`} hint="Caminhões / motoristas aptos" icon={Truck} color="green" onClick={() => go('caminhoes')} />
    </div>
    {setupDone < SETUP_STEPS.length && <section className="panel"><div className="panel-heading"><div><h2>Configuração inicial</h2><p>Cadastre a base da operação para conseguir planejar viagens. {setupDone} de {SETUP_STEPS.length} concluídos.</p></div><div className="setup-progress"><i style={{ width: `${(setupDone / SETUP_STEPS.length) * 100}%` }} /></div></div>
      <div className="setup-grid">{SETUP_STEPS.map((step, index) => { const done = (data[step.key] || []).length > 0; return <button key={step.key} className={`setup-step ${done ? 'done' : ''}`} onClick={() => go(step.page)}><span className="setup-index">{done ? <Check size={13} /> : index + 1}</span><span><b>{step.title}</b><small>{done ? `${data[step.key].length} cadastrado(s)` : step.text}</small></span><ChevronRight size={15} /></button>; })}</div>
    </section>}
    <div className="overview-bottom">
      <section className="panel"><div className="panel-heading"><div><h2>Viagens em andamento</h2><p>Sequência de entregas e retorno ao CD.</p></div><button className="text-button" onClick={() => go('viagens')}>Ver todas <ArrowRight size={15} /></button></div>
        {onRoad.length ? <div className="table-wrap"><table><thead><tr><th>Viagem</th><th>Motorista</th><th>Caminhão</th><th>Distância</th><th>Previsão</th><th /></tr></thead><tbody>{onRoad.slice(0, 6).map(t => <tr key={t.id}><td><button className="table-link" onClick={() => onSelectTrip(t.id)}>{tripCode(t.id)}</button></td><td>{t.motorista?.nome || '—'}</td><td>{t.caminhao?.placa || '—'}</td><td>{t.distanciaKm ? `${brNumber(t.distanciaKm)} km` : '—'}</td><td>{brDate(t.dataPrevista)}</td><td><button className="icon-button small" aria-label="Abrir viagem" onClick={() => onSelectTrip(t.id)}><ChevronRight size={17} /></button></td></tr>)}</tbody></table></div>
          : <EmptyState icon={Route} title="Nenhuma viagem em trânsito" text="Quando uma viagem for despachada, o acompanhamento aparece aqui." />}
      </section>
      <section className="panel"><div className="panel-heading"><div><h2>Prazos mais próximos</h2><p>Cargas aguardando viagem.</p></div></div>
        {urgent.length ? <div className="deadline-list">{urgent.map(c => { const d = daysLeft(c.prazoEntrega); return <button key={c.id} className="deadline-row" onClick={() => go('cargas')}><span><b>{c.descricao}</b><small>{c.cliente?.nome} · {c.enderecoEntrega?.cidade || c.cliente?.endereco?.cidade}</small></span><span className={`deadline-tag ${d < 0 ? 'late' : d <= 2 ? 'soon' : ''}`}>{d < 0 ? `${-d}d atrasada` : d === 0 ? 'Hoje' : `${d}d`}</span></button>; })}</div>
          : <EmptyState icon={Clock3} title="Nenhum prazo pendente" text="Cargas com prazo de entrega aparecem aqui, das mais urgentes para as demais." />}
      </section>
    </div>
  </div>;
}

function MetricCard({ title, value, hint, icon: Icon, color, onClick }) { return <button className="metric-card" onClick={onClick}><div className="metric-top"><span>{title}</span><span className={`metric-icon ${color}`}><Icon size={18} /></span></div><div className="metric-value">{value}</div><p>{hint}</p></button>; }
function EmptyState({ icon: Icon, title, text, action }) { return <div className="empty-state"><span className="empty-icon"><Icon size={22} /></span><b>{title}</b><p>{text}</p>{action}</div>; }

const addrFields = [
  { name: 'endereco.cep', label: 'CEP', maxLength: 9, normalize: 'digits', placeholder: '00000-000' },
  { name: 'endereco.logradouro', label: 'Logradouro', required: true, placeholder: 'Rua, avenida…' },
  { name: 'endereco.numero', label: 'Número', maxLength: 10 },
  { name: 'endereco.complemento', label: 'Complemento' },
  { name: 'endereco.bairro', label: 'Bairro' },
  { name: 'endereco.cidade', label: 'Cidade', required: true },
  { name: 'endereco.uf', label: 'UF', required: true, maxLength: 2, normalize: 'upper', placeholder: 'SP' },
];
const STATUS_TRUCK_OPTIONS = [{ value: 'DISPONIVEL', label: 'Disponível para viagens' }, { value: 'MANUTENCAO', label: 'Em manutenção' }];
const usedBodyIds = (data, exceptTruckId) => new Set((data.caminhoes || []).filter(t => t.id !== exceptTruckId).map(t => t.carroceria?.id));

const CRUD_CONFIG = {
  cargas: {
    endpoint: 'cargas', singular: 'carga', title: 'Cargas', description: 'O que precisa ser coletado no fornecedor e entregue ao cliente.', icon: Package,
    editable: row => row.status === 'PENDENTE', lockedReason: 'Esta carga já está em uma viagem.',
    empty: { descricao: '', tipoCarga: null, fornecedor: null, cliente: null, quantidadeCaixas: 1, comprimentoCaixa: '', larguraCaixa: '', alturaCaixa: '', pesoCaixaKg: '', prazoEntrega: '', enderecoEntrega: null },
    fields: [
      { name: 'descricao', label: 'Descrição', required: true, wide: true, placeholder: 'Ex.: 40 caixas de eletrônicos' },
      { name: 'tipoCarga.id', label: 'Tipo de carga', type: 'select', source: 'tipos-carga', optionLabel: 'nome', required: true },
      { name: 'prazoEntrega', label: 'Prazo de entrega', type: 'date' },
      { name: 'fornecedor.id', label: 'Coleta (fornecedor)', type: 'select', source: 'fornecedores', optionLabel: 'razaoSocial', required: true },
      { name: 'cliente.id', label: 'Entrega (cliente)', type: 'select', source: 'clientes', optionLabel: 'nome', required: true },
      { name: 'quantidadeCaixas', label: 'Quantidade de volumes', type: 'number', required: true, min: 1, step: 1 },
      { name: 'pesoCaixaKg', label: 'Peso por volume (kg)', type: 'number', step: 'any', required: true, min: 0.001 },
      { name: 'comprimentoCaixa', label: 'Comprimento do volume (m)', type: 'number', step: 'any', required: true, min: 0.001 },
      { name: 'larguraCaixa', label: 'Largura do volume (m)', type: 'number', step: 'any', required: true, min: 0.001 },
      { name: 'alturaCaixa', label: 'Altura do volume (m)', type: 'number', step: 'any', required: true, min: 0.001 },
    ],
    columns: [
      { key: 'descricao', label: 'Carga' }, { key: 'cliente.nome', label: 'Cliente' },
      { key: 'destino', label: 'Destino', render: r => { const e = r.enderecoEntrega || r.cliente?.endereco; return e ? `${e.cidade}/${e.uf}` : '—'; } },
      { key: 'peso', label: 'Peso total', render: r => `${brNumber(r.pesoTotalKg)} kg` },
      { key: 'prazoEntrega', label: 'Prazo', type: 'date' }, { key: 'status', label: 'Status', type: 'status' },
    ],
  },
  fornecedores: {
    endpoint: 'fornecedores', singular: 'fornecedor', title: 'Fornecedores', description: 'Empresas e locais onde as cargas são coletadas.', icon: Warehouse,
    empty: { razaoSocial: '', nomeFantasia: '', cnpj: '', telefone: '', email: '', ativo: true, endereco: {} },
    fields: [
      { name: 'razaoSocial', label: 'Razão social', required: true }, { name: 'nomeFantasia', label: 'Nome fantasia' },
      { name: 'cnpj', label: 'CNPJ', required: true, maxLength: 18, normalize: 'digits', placeholder: '00.000.000/0000-00' }, { name: 'telefone', label: 'Telefone' },
      { name: 'email', label: 'E-mail', type: 'email', wide: true }, ...addrFields,
      { name: 'ativo', label: 'Fornecedor ativo', type: 'checkbox', hint: 'Fornecedores inativos não aparecem para novas cargas.' },
    ],
    columns: [{ key: 'razaoSocial', label: 'Razão social' }, { key: 'nomeFantasia', label: 'Nome fantasia' }, { key: 'cnpj', label: 'CNPJ', render: r => formatDoc(r.cnpj) }, { key: 'cidade', label: 'Cidade', render: r => r.endereco ? `${r.endereco.cidade}/${r.endereco.uf}` : '—' }, { key: 'ativo', label: 'Situação', type: 'active' }],
  },
  clientes: {
    endpoint: 'clientes', singular: 'cliente', title: 'Clientes', description: 'Destinatários e o endereço padrão de entrega.', icon: Building2,
    empty: { nome: '', documento: '', telefone: '', email: '', ativo: true, endereco: {} },
    fields: [
      { name: 'nome', label: 'Nome / razão social', required: true }, { name: 'documento', label: 'CPF ou CNPJ', required: true, maxLength: 18, normalize: 'digits' },
      { name: 'telefone', label: 'Telefone' }, { name: 'email', label: 'E-mail', type: 'email' }, ...addrFields,
      { name: 'horarioAbertura', label: 'Recebe a partir de', type: 'time', hint: 'Opcional. Vale para todos os dias.' },
      { name: 'horarioFechamento', label: 'Recebe até', type: 'time', hint: 'Fora desse horário, a previsão inclui a espera até abrir.' },
      { name: 'ativo', label: 'Cliente ativo', type: 'checkbox', hint: 'Clientes inativos não aparecem para novas cargas.' },
    ],
    columns: [{ key: 'nome', label: 'Nome' }, { key: 'documento', label: 'Documento', render: r => formatDoc(r.documento) }, { key: 'cidade', label: 'Cidade', render: r => r.endereco ? `${r.endereco.cidade}/${r.endereco.uf}` : '—' }, { key: 'recebimento', label: 'Recebimento', render: r => r.horarioAbertura && r.horarioFechamento ? `${r.horarioAbertura.slice(0, 5)} às ${r.horarioFechamento.slice(0, 5)}` : 'Qualquer horário' }, { key: 'telefone', label: 'Telefone' }, { key: 'ativo', label: 'Situação', type: 'active' }],
  },
  motoristas: {
    endpoint: 'motoristas', singular: 'motorista', title: 'Motoristas', description: 'Habilitação, disponibilidade e acesso ao app do motorista.', icon: Users,
    editable: row => row.disponivel, lockedReason: 'O motorista está escalado em uma viagem.',
    empty: { nome: '', cpf: '', cnhNumero: '', cnhCategoria: 'E', cnhValidade: '', telefone: '', ativo: true },
    fields: [
      { name: 'nome', label: 'Nome completo', required: true, wide: true }, { name: 'cpf', label: 'CPF', required: true, maxLength: 14, normalize: 'digits', placeholder: '000.000.000-00' },
      { name: 'telefone', label: 'Telefone' }, { name: 'cnhNumero', label: 'Número da CNH', required: true, maxLength: 11, normalize: 'digits' },
      { name: 'cnhCategoria', label: 'Categoria da CNH', type: 'selectStatic', options: ['B', 'C', 'D', 'E'].map(v => ({ value: v, label: v })), required: true, hint: 'Para dirigir caminhão: C, D ou E.' },
      { name: 'cnhValidade', label: 'Validade da CNH', type: 'date', required: true },
      { name: 'ativo', label: 'Motorista ativo', type: 'checkbox', hint: 'Motoristas inativos não podem ser escalados nem entrar no app.' },
    ],
    columns: [
      { key: 'nome', label: 'Motorista' }, { key: 'cnhCategoria', label: 'CNH', render: r => <span className={CNH_OK_CAMINHAO.includes(r.cnhCategoria) ? '' : 'text-warn'} title={CNH_OK_CAMINHAO.includes(r.cnhCategoria) ? '' : 'Categoria B não habilita caminhão'}>{r.cnhCategoria}</span> },
      { key: 'cnhValidade', label: 'Validade', render: r => <span className={r.cnhValidade < todayIso() ? 'text-warn' : ''}>{brDate(r.cnhValidade)}{r.cnhValidade < todayIso() ? ' · vencida' : ''}</span> },
      { key: 'acesso', label: 'Acesso ao app', render: (r, data) => (data.motoristas_acessos || {})[r.id] ? <span className="access-chip on"><KeyRound size={12} />{data.motoristas_acessos[r.id]}</span> : <span className="access-chip">Sem acesso</span> },
      { key: 'disponivel', label: 'Situação', type: 'availability' },
    ],
  },
  caminhoes: {
    endpoint: 'caminhoes', singular: 'caminhão', title: 'Caminhões', description: 'Veículos, peso bruto total e a carroceria instalada.', icon: Truck,
    editable: row => row.status === 'DISPONIVEL' || row.status === 'MANUTENCAO', lockedReason: 'O caminhão está reservado ou em viagem.',
    empty: { placa: '', marca: '', modelo: '', anoFabricacao: '', carroceria: null, capacidadePesoKg: '', taraKg: '', alturaTotalM: '', larguraTotalM: '', comprimentoTotalM: '', consumoKmPorLitro: '', status: 'DISPONIVEL', ativo: true },
    fields: [
      { name: 'placa', label: 'Placa', required: true, maxLength: 8, normalize: 'plate', placeholder: 'ABC1D23' }, { name: 'anoFabricacao', label: 'Ano de fabricação', type: 'number', min: 1950, max: 2100, step: 1 },
      { name: 'marca', label: 'Marca' }, { name: 'modelo', label: 'Modelo', required: true },
      { name: 'carroceria.id', label: 'Carroceria instalada', type: 'select', source: 'carrocerias', wide: true, required: true, optionText: truckBodyLabel, optionFilter: (option, data, row) => !usedBodyIds(data, row?.id).has(option.id), emptyText: 'Nenhuma carroceria livre. Cadastre uma em Carrocerias.' },
      { name: 'capacidadePesoKg', label: 'Peso bruto total – PBT (kg)', type: 'number', step: 'any', required: true, min: 1, hint: 'Limite legal: tara + carroceria + carga.' },
      { name: 'taraKg', label: 'Tara do caminhão (kg)', type: 'number', step: 'any', required: true, min: 0, hint: 'Peso do veículo vazio, sem a carroceria.' },
      { name: 'alturaTotalM', label: 'Altura total (m)', type: 'number', step: '0.01', min: 0.5, max: 5, hint: 'Do chão ao ponto mais alto. Evita rotas sob viadutos baixos.' },
      { name: 'larguraTotalM', label: 'Largura total (m)', type: 'number', step: '0.01', min: 0.5, max: 3.2 },
      { name: 'comprimentoTotalM', label: 'Comprimento total (m)', type: 'number', step: '0.01', min: 1, max: 30 },
      { name: 'consumoKmPorLitro', label: 'Consumo médio (km/l)', type: 'number', step: '0.1', min: 0.1, max: 30, hint: 'Opcional. Usado na estimativa de CO₂.' },
      { name: 'status', label: 'Situação', type: 'selectStatic', options: STATUS_TRUCK_OPTIONS, editOnly: true },
      { name: 'ativo', label: 'Caminhão ativo', type: 'checkbox', hint: 'Caminhões inativos não aparecem no planejamento.' },
    ],
    columns: [{ key: 'placa', label: 'Placa', render: r => formatPlate(r.placa) }, { key: 'modelo', label: 'Veículo', render: r => [r.marca, r.modelo].filter(Boolean).join(' ') }, { key: 'carroceria', label: 'Carroceria', render: r => r.carroceria?.tipoCarroceria?.nome || '—' }, { key: 'capacidadePesoKg', label: 'PBT', render: r => `${brNumber(r.capacidadePesoKg)} kg` }, { key: 'status', label: 'Status', type: 'status' }],
  },
  carrocerias: {
    endpoint: 'carrocerias', singular: 'carroceria', title: 'Carrocerias', description: 'Dimensões, capacidade útil e peso próprio, usados no cálculo de compatibilidade.', icon: Boxes,
    empty: { capacidadePesoKg: '', pesoProprioKg: '', tipoCarroceria: null, comprimentoCarroceria: '', larguraCarroceria: '', alturaCarroceria: '' },
    fields: [
      { name: 'tipoCarroceria.id', label: 'Tipo de carroceria', type: 'select', source: 'tipos-carroceria', optionLabel: 'nome', required: true, wide: true },
      { name: 'capacidadePesoKg', label: 'Capacidade útil (kg)', type: 'number', step: 'any', required: true, min: 1, hint: 'Quanto de carga ela suporta.' },
      { name: 'pesoProprioKg', label: 'Peso próprio (kg)', type: 'number', step: 'any', required: true, min: 0, hint: 'Peso da carroceria vazia.' },
      { name: 'comprimentoCarroceria', label: 'Comprimento interno (m)', type: 'number', step: 'any', required: true, min: 0.01 },
      { name: 'larguraCarroceria', label: 'Largura interna (m)', type: 'number', step: 'any', required: true, min: 0.01 },
      { name: 'alturaCarroceria', label: 'Altura interna (m)', type: 'number', step: 'any', required: true, min: 0.01 },
    ],
    columns: [{ key: 'tipoCarroceria.nome', label: 'Tipo' }, { key: 'dims', label: 'Dimensões (C × L × A)', render: r => `${brNumber(r.comprimentoCarroceria)} × ${brNumber(r.larguraCarroceria)} × ${brNumber(r.alturaCarroceria)} m` }, { key: 'capacidadePesoKg', label: 'Capacidade útil', render: r => `${brNumber(r.capacidadePesoKg)} kg` }, { key: 'caminhao', label: 'Instalada em', render: (r, data) => { const t = (data.caminhoes || []).find(c => c.carroceria?.id === r.id); return t ? formatPlate(t.placa) : <span className="muted">Livre</span>; } }],
  },
  'tipos-carga': {
    endpoint: 'tipos-carga', singular: 'tipo de carga', title: 'Tipos de carga', description: 'Em quais carrocerias cada tipo pode viajar e se pode dividir o caminhão.', icon: Package,
    empty: { nome: '', descricao: '', permiteCompartilhamento: false, ativo: true, carroceriasCompativeis: [] },
    fields: [
      { name: 'nome', label: 'Nome do tipo', required: true }, { name: 'descricao', label: 'Descrição' },
      { name: 'carroceriasCompativeis', label: 'Carrocerias compatíveis', type: 'multi', source: 'tipos-carroceria', optionLabel: 'nome', hint: 'Nenhuma marcada = aceita qualquer carroceria.' },
      { name: 'permiteCompartilhamento', label: 'Pode dividir o caminhão com outras cargas', type: 'checkbox', hint: 'Desmarcado: cargas deste tipo sempre viajam sozinhas.' },
      { name: 'ativo', label: 'Tipo ativo', type: 'checkbox' },
    ],
    columns: [{ key: 'nome', label: 'Tipo de carga' }, { key: 'descricao', label: 'Descrição' }, { key: 'permiteCompartilhamento', label: 'Divide caminhão', type: 'boolean' }, { key: 'carroceriasCompativeis', label: 'Carrocerias', render: r => r.carroceriasCompativeis?.length ? r.carroceriasCompativeis.map(c => c.nome).join(', ') : 'Qualquer' }],
  },
  usuarios: {
    endpoint: 'usuarios', singular: 'usuário', title: 'Usuários', description: 'Quem acessa o painel da logística. Cada ação fica registrada com o nome de quem fez.', icon: ShieldCheck, adminOnly: true,
    deleteVerb: 'Desativar', deleteNote: 'O usuário não conseguirá mais entrar. O histórico com o nome dele é mantido.',
    empty: { nome: '', email: '', perfil: 'OPERADOR', ativo: true, senha: '' },
    fields: [
      { name: 'nome', label: 'Nome', required: true, wide: true },
      { name: 'email', label: 'E-mail (login)', type: 'email', required: true },
      { name: 'perfil', label: 'Perfil', type: 'selectStatic', required: true, options: [{ value: 'OPERADOR', label: 'Operador' }, { value: 'ADMIN', label: 'Administrador' }], hint: 'Administrador também gerencia usuários.' },
      { name: 'senha', label: 'Senha', type: 'password', minLength: 10, maxLength: 72, requiredOnCreate: true, wide: true, hint: 'Ao editar, preencha só para redefinir a senha (as sessões abertas desse usuário são encerradas).' },
      { name: 'ativo', label: 'Usuário ativo', type: 'checkbox', editOnly: true, hint: 'Usuários inativos não conseguem entrar.' },
    ],
    columns: [
      { key: 'nome', label: 'Nome' }, { key: 'email', label: 'E-mail' },
      { key: 'perfil', label: 'Perfil', render: r => r.perfil === 'ADMIN' ? 'Administrador' : 'Operador' },
      { key: 'ultimoAcessoEm', label: 'Último acesso', render: r => r.ultimoAcessoEm ? brDateTime(r.ultimoAcessoEm) : 'Nunca' },
      { key: 'situacao', label: 'Situação', render: r => !r.ativo ? <span className="boolean">Inativo</span> : r.bloqueadoAte ? <span className="text-warn">Bloqueado até {brDateTime(r.bloqueadoAte)}</span> : <span className="boolean yes"><Check size={13} />Ativo</span> },
    ],
  },
  'tipos-carroceria': {
    endpoint: 'tipos-carroceria', singular: 'tipo de carroceria', title: 'Tipos de carroceria', description: 'Categorias usadas na compatibilidade com os tipos de carga.', icon: Settings2,
    empty: { nome: '', descricao: '', ativo: true },
    fields: [{ name: 'nome', label: 'Nome', required: true, placeholder: 'Ex.: Baú' }, { name: 'descricao', label: 'Descrição' }, { name: 'ativo', label: 'Tipo ativo', type: 'checkbox' }],
    columns: [{ key: 'nome', label: 'Tipo' }, { key: 'descricao', label: 'Descrição' }, { key: 'ativo', label: 'Situação', type: 'active' }],
  },
};

const digitsOnly = v => String(v ?? '').replace(/\D/g, '');
function formatDoc(v) {
  const d = digitsOnly(v);
  if (d.length === 11) return d.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4');
  if (d.length === 14) return d.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/, '$1.$2.$3/$4-$5');
  return v || '—';
}
const formatPlate = v => v && v.length === 7 ? `${v.slice(0, 3)}-${v.slice(3)}` : v || '—';
function normalizeValue(field, value) {
  if (typeof value !== 'string') return value;
  if (field.normalize === 'digits') return digitsOnly(value);
  if (field.normalize === 'upper') return value.trim().toUpperCase();
  if (field.normalize === 'plate') return value.replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
  return value.trim();
}

function CrudPage({ session, data, refresh, showNotice, config }) {
  const [rows, setRows] = useState([]); const [loading, setLoading] = useState(false);
  const [modal, setModal] = useState(null); const [query, setQuery] = useState('');
  const load = useCallback(async () => {
    setLoading(true);
    try { setRows(await api(`/api/${config.endpoint}`, { token: session.token }) || []); }
    catch (e) { showNotice(e.message, 'error'); }
    finally { setLoading(false); }
  }, [config.endpoint, session.token]);
  useEffect(() => { load(); }, [load]);
  const q = query.trim().toLowerCase();
  const filtered = q ? rows.filter(row => config.columns.some(col => String(col.render ? (typeof col.render(row, data) === 'string' ? col.render(row, data) : '') : deepGet(row, col.key) ?? '').toLowerCase().includes(q)) || JSON.stringify(row).toLowerCase().includes(q)) : rows;
  async function remove(row) {
    const name = row.nome || row.razaoSocial || row.descricao || (row.placa && formatPlate(row.placa)) || `#${row.id}`;
    if (!window.confirm(config.deleteVerb ? `${config.deleteVerb} ${config.singular} "${name}"? ${config.deleteNote || ''}` : `Excluir ${config.singular} "${name}"? Esta ação não pode ser desfeita.`)) return;
    try { await api(`/api/${config.endpoint}/${row.id}`, { token: session.token, method: 'DELETE' }); showNotice(config.deleteVerb ? `${config.singular[0].toUpperCase()}${config.singular.slice(1)} desativado.` : 'Registro excluído.'); load(); refresh(); }
    catch (e) { showNotice(e.message, 'error'); }
  }
  async function save(form) {
    const payload = makePayload(config, form);
    await api(modal.row ? `/api/${config.endpoint}/${modal.row.id}` : `/api/${config.endpoint}`, { token: session.token, method: modal.row ? 'PUT' : 'POST', body: JSON.stringify(payload) });
    showNotice(modal.row ? 'Alterações salvas.' : 'Cadastro criado.'); setModal(null); load(); refresh();
  }
  const Icon = config.icon;
  return <section className="panel crud-panel"><div className="panel-heading"><div className="crud-title"><span className="crud-icon"><Icon size={19} /></span><div><h2>{config.title}</h2><p>{config.description}</p></div></div><button className="button primary" onClick={() => setModal({ row: null })}><Plus size={16} /> Adicionar {config.singular}</button></div>
    {rows.length > 0 && <div className="table-tools"><label className="search-box"><Search size={16} /><input placeholder={`Buscar ${config.title.toLowerCase()}…`} value={query} onChange={e => setQuery(e.target.value)} /></label><span className="row-count">{filtered.length === rows.length ? `${rows.length} registro(s)` : `${filtered.length} de ${rows.length}`}</span></div>}
    {loading && !rows.length ? <LoadingBlock /> : filtered.length ? <div className="table-wrap"><table><thead><tr>{config.columns.map(c => <th key={c.key}>{c.label}</th>)}<th className="actions-col"><span className="sr-only">Ações</span></th></tr></thead><tbody>{filtered.map(row => {
      const editable = config.editable ? config.editable(row) : true;
      return <tr key={row.id}>{config.columns.map(col => <td key={col.key}>{renderCell(row, col, data)}</td>)}<td><div className="row-actions">
        {config.endpoint === 'motoristas' && <button className="icon-button small" title={(data.motoristas_acessos || {})[row.id] ? 'Redefinir senha de acesso ao app' : 'Criar acesso ao app'} onClick={() => setModal({ row, access: true })}><KeyRound size={15} /></button>}
        <button className="icon-button small" title={editable ? 'Editar' : config.lockedReason} disabled={!editable} onClick={() => setModal({ row })}><Pencil size={15} /></button>
        <button className="icon-button small danger-hover" title={editable ? (config.deleteVerb || 'Excluir') : config.lockedReason} disabled={!editable} onClick={() => remove(row)}><Trash2 size={15} /></button>
      </div></td></tr>;
    })}</tbody></table></div> : rows.length ? <EmptyState icon={Search} title="Nada encontrado" text="Nenhum registro corresponde à busca." action={<button className="button secondary" onClick={() => setQuery('')}>Limpar busca</button>} />
      : <EmptyState icon={Icon} title={`Nenhum(a) ${config.singular} cadastrado(a)`} text={config.description} action={<button className="button primary" onClick={() => setModal({ row: null })}><Plus size={16} /> Adicionar {config.singular}</button>} />}
    {modal && <EntityModal config={config} session={session} data={data} modal={modal} onClose={() => setModal(null)} onSave={save} showNotice={showNotice} refresh={refresh} />}
  </section>;
}

function renderCell(row, column, data) {
  if (column.render) return column.render(row, data) ?? '—';
  const value = deepGet(row, column.key);
  if (column.type === 'status') return <StatusBadge value={value} />;
  if (column.type === 'date') return brDate(value);
  if (column.type === 'boolean') return value ? <span className="boolean yes"><Check size={13} />Sim</span> : <span className="boolean">Não</span>;
  if (column.type === 'active') return value ? <span className="boolean yes"><Check size={13} />Ativo</span> : <span className="boolean">Inativo</span>;
  if (column.type === 'availability') return <StatusBadge value={!row.ativo ? 'INATIVO' : row.disponivel ? 'DISPONIVEL' : 'EM_VIAGEM'} />;
  return value === '' || value == null ? '—' : value;
}

function fromRow(config, row) {
  const form = structuredClone(config.empty);
  config.fields.forEach(field => {
    let value = deepGet(row, field.name);
    if (field.type === 'multi') value = (value || []).map(item => String(item.id));
    if (field.type === 'time' && typeof value === 'string') value = value.slice(0, 5); // "07:00:00" → "07:00"
    deepSet(form, field.name, value ?? (field.type === 'checkbox' ? false : ''));
  });
  if (config.endpoint === 'cargas') { form.temEnderecoAlternativo = Boolean(row.enderecoEntrega); form.enderecoEntrega = structuredClone(row.enderecoEntrega || {}); }
  return form;
}

function makePayload(config, form) {
  const result = structuredClone(config.empty);
  config.fields.forEach(field => {
    let value = normalizeValue(field, deepGet(form, field.name));
    if (field.name.endsWith('.id')) {
      // "tipoCarroceria.id" vira { tipoCarroceria: { id: 1 } } (ou null se nada foi escolhido)
      deepSet(result, field.name.slice(0, -3), value ? { id: Number(value) } : null);
      return;
    }
    if (field.type === 'number') value = value === '' || value == null ? null : Number(value);
    if (field.type === 'multi') value = (value || []).map(id => ({ id: Number(id) }));
    if (value === '') value = null; // campo opcional vazio vai como null, não como texto vazio
    deepSet(result, field.name, value);
  });
  if (config.endpoint === 'cargas') {
    delete result.temEnderecoAlternativo;
    if (!form.temEnderecoAlternativo) result.enderecoEntrega = null;
    else {
      result.enderecoEntrega = {};
      addrFields.forEach(field => {
        const key = field.name.replace('endereco.', '');
        const value = normalizeValue(field, (form.enderecoEntrega || {})[key]);
        result.enderecoEntrega[key] = value === '' ? null : value;
      });
    }
  }
  return result;
}

function EntityModal({ config, session, data, modal, onClose, onSave, showNotice, refresh }) {
  const [form, setForm] = useState(() => modal.access ? { usuario: '', senha: '' } : modal.row ? fromRow(config, modal.row) : structuredClone(config.empty));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const hasAccess = modal.access && (data.motoristas_acessos || {})[modal.row.id];
  const title = modal.access ? (hasAccess ? 'Redefinir acesso ao app' : 'Criar acesso ao app') : `${modal.row ? 'Editar' : 'Adicionar'} ${config.singular}`;
  useEffect(() => { if (hasAccess) setForm(f => ({ ...f, usuario: hasAccess })); }, [hasAccess]);
  function change(field, value) { setForm(current => { const next = structuredClone(current); deepSet(next, field.name, value); return next; }); }
  async function submit(event) {
    event.preventDefault(); setBusy(true); setError('');
    try {
      if (modal.access) {
        await api(`/api/motoristas/${modal.row.id}/acesso`, { token: session.token, method: 'POST', body: JSON.stringify({ usuario: form.usuario.trim(), senha: form.senha }) });
        showNotice(hasAccess ? 'Senha redefinida. Sessões abertas no celular foram encerradas.' : 'Acesso criado. Envie o usuário e a senha ao motorista.'); refresh(); onClose();
      } else await onSave(form);
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }
  const fields = modal.access ? [
    { name: 'usuario', label: 'Usuário', required: true, hint: 'Letras, números, ponto ou hífen. Ex.: joao.silva' },
    { name: 'senha', label: hasAccess ? 'Nova senha' : 'Senha', type: 'password', required: true, minLength: 10, maxLength: 72, hint: 'Mínimo de 10 caracteres.' },
  ] : config.fields.filter(f => !f.editOnly || modal.row);
  return <div className="modal-backdrop" onMouseDown={e => { if (e.target === e.currentTarget) onClose(); }}><section className="modal-card" role="dialog" aria-modal="true" aria-label={title}><div className="modal-header"><div><p className="eyebrow">{modal.access ? `MOTORISTA · ${modal.row.nome.toUpperCase()}` : config.title.toUpperCase()}</p><h2>{title}</h2>{modal.row && !modal.access && <small>{modal.row.nome || modal.row.razaoSocial || modal.row.descricao || formatPlate(modal.row.placa) || `#${modal.row.id}`}</small>}</div><button className="icon-button" aria-label="Fechar" onClick={onClose}><X size={19} /></button></div>
    <form className="entity-form" onSubmit={submit}>
      {fields.map(field => {
        if (field.type === 'checkbox') return <label key={field.name} className="toggle-field"><span><b>{field.label}</b>{field.hint && <small>{field.hint}</small>}</span><input type="checkbox" checked={Boolean(deepGet(form, field.name))} onChange={e => change(field, e.target.checked)} /></label>;
        if (field.type === 'multi') { const options = data[field.source] || []; return <Field key={field.name} label={field.label} hint={field.hint} wide group>{options.length ? <div className="check-list">{options.map(option => <label key={option.id}><input type="checkbox" checked={(deepGet(form, field.name) || []).includes(String(option.id))} onChange={e => change(field, e.target.checked ? [...(deepGet(form, field.name) || []), String(option.id)] : (deepGet(form, field.name) || []).filter(id => id !== String(option.id)))} /><span>{option[field.optionLabel]}</span></label>)}</div> : <small className="muted">Nenhum tipo de carroceria cadastrado ainda.</small>}</Field>; }
        if (field.type === 'select' || field.type === 'selectStatic') {
          const options = field.type === 'selectStatic' ? field.options
            : (data[field.source] || []).filter(o => !field.optionFilter || field.optionFilter(o, data, modal.row) || String(o.id) === String(deepGet(form, field.name)))
              .filter(o => o.ativo !== false || String(o.id) === String(deepGet(form, field.name)))
              .map(o => ({ value: o.id, label: field.optionText ? field.optionText(o) : o[field.optionLabel] }));
          return <Field key={field.name} label={field.label} hint={!options.length && field.emptyText ? field.emptyText : field.hint} wide={field.wide}><select required={field.required} value={deepGet(form, field.name) ?? ''} onChange={e => change(field, e.target.value)}><option value="">Selecione…</option>{options.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}</select></Field>;
        }
        return <Field key={field.name} label={field.label} hint={field.hint} wide={field.wide}><input type={field.type || 'text'} required={field.required || (field.requiredOnCreate && !modal.row)} min={field.min} max={field.max} maxLength={field.maxLength} step={field.step} minLength={field.minLength} placeholder={field.placeholder} value={deepGet(form, field.name) ?? ''} onChange={e => change(field, e.target.value)} autoComplete={field.type === 'password' ? 'new-password' : 'off'} /></Field>;
      })}
      {!modal.access && config.endpoint === 'cargas' && <div className="address-toggle"><label className="toggle-field"><span><b>Entregar em outro endereço</b><small>Use quando esta carga não vai para o endereço cadastrado do cliente.</small></span><input type="checkbox" checked={Boolean(form.temEnderecoAlternativo)} onChange={e => setForm(current => ({ ...current, temEnderecoAlternativo: e.target.checked, enderecoEntrega: current.enderecoEntrega || {} }))} /></label>{form.temEnderecoAlternativo && <div className="nested-fields">{addrFields.map(field => <Field key={field.name} label={field.label}><input required={field.required} maxLength={field.maxLength} placeholder={field.placeholder} value={(form.enderecoEntrega || {})[field.name.replace('endereco.', '')] ?? ''} onChange={e => setForm(current => { const next = structuredClone(current); next.enderecoEntrega = next.enderecoEntrega || {}; next.enderecoEntrega[field.name.replace('endereco.', '')] = e.target.value; return next; })} /></Field>)}</div>}</div>}
      {error && <div className="inline-error form-error"><AlertCircle size={16} />{error}</div>}
      <div className="modal-footer"><button type="button" className="button secondary" onClick={onClose}>Cancelar</button><button className="button primary" disabled={busy}>{busy ? <span className="spinner" /> : <><Check size={16} /> {modal.access ? 'Salvar acesso' : modal.row ? 'Salvar alterações' : 'Adicionar'}</>}</button></div>
    </form>
  </section></div>;
}

function TripPage({ session, data, refresh, showNotice, selectedTrip, setSelectedTrip, plannerRequested, clearPlannerRequest }) {
  const [plannerOpen, setPlannerOpen] = useState(false);
  const [suggestOpen, setSuggestOpen] = useState(false);
  const [filter, setFilter] = useState('ATIVAS');
  useEffect(() => { if (plannerRequested) { setPlannerOpen(true); clearPlannerRequest(); } }, [plannerRequested]);
  const all = data.viagens || [];
  const FILTERS = [['ATIVAS', 'Em aberto', t => ['PENDENTE', 'ALOCADA', 'EM_TRANSITO'].includes(t.status)], ['ALOCADA', 'Para despachar', t => t.status === 'ALOCADA'], ['EM_TRANSITO', 'Em trânsito', t => t.status === 'EM_TRANSITO'], ['CONCLUIDA', 'Concluídas', t => t.status === 'CONCLUIDA'], ['CANCELADA', 'Canceladas', t => t.status === 'CANCELADA'], ['ENCERRADA', 'Encerradas', t => t.status === 'ENCERRADA'], ['TODAS', 'Todas', () => true]];
  const match = FILTERS.find(f => f[0] === filter)[2];
  const trips = all.filter(match).sort((a, b) => new Date(b.dataSolicitacao || 0) - new Date(a.dataSolicitacao || 0));
  const pending = (data.cargas_pendentes || []).length;
  return <div className="page-stack"><PageHeader kicker="PLANEJAMENTO E DESPACHO" title="Viagens" description="Monte rotas compatíveis, confira o carregamento, escale o motorista e acompanhe até o retorno ao CD." action={<div className="header-actions"><button className="button secondary" onClick={() => setSuggestOpen(true)} disabled={!pending} title={pending ? 'Agrupar cargas pendentes automaticamente' : 'Não há cargas aguardando viagem'}><Sparkles size={16} /> Sugerir viagens</button><button className="button primary" onClick={() => setPlannerOpen(true)} disabled={!pending} title={pending ? '' : 'Não há cargas aguardando viagem'}><Plus size={17} /> Planejar viagem</button></div>} />
    <div className="filter-row"><div className="filter-tabs">{FILTERS.map(([id, label, fn]) => { const n = all.filter(fn).length; return <button key={id} className={filter === id ? 'active' : ''} onClick={() => setFilter(id)}>{label}{n > 0 && <span className="tab-count">{n}</span>}</button>; })}</div></div>
    {trips.length ? <div className="trip-list">{trips.map(trip => <TripCard key={trip.id} trip={trip} session={session} data={data} refresh={refresh} showNotice={showNotice} expanded={selectedTrip === trip.id} onToggle={() => setSelectedTrip(selectedTrip === trip.id ? null : trip.id)} />)}</div>
      : <EmptyState icon={Route} title={filter === 'ATIVAS' ? 'Nenhuma viagem em aberto' : 'Nenhuma viagem nesta etapa'} text={pending ? `Há ${pending} carga(s) aguardando. Planeje uma viagem para despachá-las.` : 'Cadastre cargas para poder planejar viagens.'} action={pending ? <button className="button primary" onClick={() => setPlannerOpen(true)}><Plus size={16} /> Planejar viagem</button> : null} />}
    {suggestOpen && <SuggestionsModal session={session} onClose={() => setSuggestOpen(false)} refresh={refresh} showNotice={showNotice} onPlanned={id => setSelectedTrip(id)} />}
    {plannerOpen && <TripPlanner session={session} data={data} onClose={() => setPlannerOpen(false)} refresh={refresh} showNotice={showNotice} onPlanned={id => setSelectedTrip(id)} />}
  </div>;
}

function TripPlanner({ session, data, onClose, refresh, showNotice, onPlanned }) {
  const [selectedLoads, setSelectedLoads] = useState([]); const [truckId, setTruckId] = useState(''); const [busy, setBusy] = useState(false); const [note, setNote] = useState(''); const [compatibleIds, setCompatibleIds] = useState(null); const [checking, setChecking] = useState(false); const [error, setError] = useState('');
  const pending = data.cargas_pendentes || [];
  const chosen = pending.filter(c => selectedLoads.includes(c.id));
  const totalKg = chosen.reduce((sum, c) => sum + Number(c.pesoTotalKg || 0), 0);
  const totalM3 = chosen.reduce((sum, c) => sum + Number(c.volumeTotalM3 || 0), 0);
  const trucks = (data.caminhoes || []).filter(t => t.ativo && t.status === 'DISPONIVEL');
  const compatibleTrucks = compatibleIds ? trucks.filter(t => compatibleIds.has(t.id)) : [];
  useEffect(() => {
    let current = true;
    if (!selectedLoads.length) { setCompatibleIds(null); setChecking(false); return () => { current = false; }; }
    setChecking(true);
    Promise.all(selectedLoads.map(id => api(`/api/viagens/cargas/${id}/caminhoes-compativeis`, { token: session.token })))
      .then(results => {
        if (!current) return;
        const sets = results.map(list => new Set((list || []).map(truck => truck.id)));
        setCompatibleIds(sets.slice(1).reduce((a, b) => new Set([...a].filter(id => b.has(id))), sets[0] || new Set()));
      })
      .catch(e => { if (current) { setCompatibleIds(new Set()); setError(e.message); } })
      .finally(() => { if (current) setChecking(false); });
    return () => { current = false; };
  }, [selectedLoads, session.token]);
  useEffect(() => { if (truckId && compatibleIds && !compatibleIds.has(Number(truckId))) setTruckId(''); }, [compatibleIds]);
  const usage = t => { const b = t.carroceria || {}; const cap = Number(b.capacidadePesoKg || 0); const vol = Number(b.comprimentoCarroceria || 0) * Number(b.larguraCarroceria || 0) * Number(b.alturaCarroceria || 0); return { kg: cap ? Math.round((totalKg / cap) * 100) : 0, m3: vol ? Math.round((totalM3 / vol) * 100) : 0 }; };
  async function submit(event) {
    event.preventDefault(); if (!truckId || !selectedLoads.length) return;
    setBusy(true); setError('');
    try {
      // criar + planejar numa única chamada: se falhar, o backend desfaz tudo (nenhuma viagem fica salva)
      const trip = await api('/api/viagens/planejar', { token: session.token, method: 'POST', body: JSON.stringify({ caminhaoId: Number(truckId), cargaIds: selectedLoads, observacao: note.trim() || null }) });
      showNotice(`Viagem ${tripCode(trip.id)} planejada. Confira a rota e o carregamento.`); await refresh(); onPlanned(trip.id); onClose();
    } catch (e) {
      setError(e.message);
    } finally { setBusy(false); }
  }
  const toggle = id => setSelectedLoads(current => current.includes(id) ? current.filter(x => x !== id) : [...current, id]);
  return <div className="modal-backdrop"><section className="modal-card planner-modal" role="dialog" aria-modal="true" aria-label="Planejar viagem"><div className="modal-header"><div><p className="eyebrow">NOVO PLANEJAMENTO</p><h2>Planejar viagem</h2><small>A rota de caminhão é calculada com saída e retorno ao centro de distribuição.</small></div><button className="icon-button" aria-label="Fechar" onClick={onClose}><X size={19} /></button></div>
    <form onSubmit={submit} className="planner-content">
      <div className="planner-step"><span className="step-number">1</span><div><b>Escolha as cargas</b><small>Cargas que vão juntas no mesmo caminhão.</small></div></div>
      <div className="load-select-list">{pending.length ? pending.map(load => <label key={load.id} className={`load-select ${selectedLoads.includes(load.id) ? 'checked' : ''}`}><input type="checkbox" checked={selectedLoads.includes(load.id)} onChange={() => toggle(load.id)} /><span className="load-checkbox"><Check size={14} /></span><span className="load-select-main"><b>{load.descricao}</b><small>{load.cliente?.nome} · {load.enderecoEntrega?.cidade || load.cliente?.endereco?.cidade}/{load.enderecoEntrega?.uf || load.cliente?.endereco?.uf}{load.tipoCarga?.permiteCompartilhamento === false ? ' · viaja sozinha' : ''}</small></span><span className="load-select-meta">{brNumber(load.pesoTotalKg)} kg<br />{load.prazoEntrega ? `até ${brDate(load.prazoEntrega)}` : 'sem prazo'}</span></label>) : <EmptyState icon={Package} title="Sem cargas aguardando" text="Cadastre uma carga e ela aparecerá aqui." />}</div>
      {chosen.length > 0 && <div className="planner-totals"><span><b>{chosen.length}</b> carga(s)</span><span><b>{brNumber(totalKg)}</b> kg</span><span><b>{brNumber(totalM3)}</b> m³</span></div>}
      <div className="planner-step"><span className="step-number">2</span><div><b>Escolha o caminhão</b><small>Só aparecem caminhões disponíveis com carroceria, peso e volume compatíveis.</small></div></div>
      {!selectedLoads.length ? <div className="inline-hint">Selecione ao menos uma carga para ver os caminhões compatíveis.</div>
        : checking ? <div className="inline-hint"><span className="spinner dark" /> Verificando compatibilidade…</div>
        : compatibleTrucks.length ? <div className="truck-options">{compatibleTrucks.map(t => { const u = usage(t); return <label key={t.id} className={`truck-option ${String(truckId) === String(t.id) ? 'checked' : ''}`}><input type="radio" name="truck" value={t.id} checked={String(truckId) === String(t.id)} onChange={e => setTruckId(e.target.value)} /><Truck size={18} /><span className="truck-option-main"><b>{formatPlate(t.placa)} · {[t.marca, t.modelo].filter(Boolean).join(' ')}</b><small>{t.carroceria?.tipoCarroceria?.nome}</small></span><span className="usage"><span><i style={{ width: `${Math.min(u.kg, 100)}%` }} /></span><small>{u.kg}% do peso · {u.m3}% do volume</small></span></label>; })}</div>
        : <div className="inline-note"><AlertCircle size={16} /> Nenhum caminhão disponível comporta essa combinação. Tente menos cargas ou confira se a carroceria é compatível com o tipo de carga.</div>}
      <Field label="Observação para a operação (opcional)" wide><input value={note} maxLength={500} onChange={e => setNote(e.target.value)} placeholder="Ex.: carregar pela doca 3" /></Field>
      {error && <div className="inline-error"><AlertCircle size={16} />{error}</div>}
      <div className="modal-footer"><button type="button" className="button secondary" onClick={onClose}>Cancelar</button><button className="button primary" disabled={busy || !selectedLoads.length || !truckId}>{busy ? <span className="spinner" /> : <><Route size={16} /> Calcular rota</>}</button></div>
    </form>
  </section></div>;
}

function TripCard({ trip, session, data, refresh, showNotice, expanded, onToggle }) {
  const [details, setDetails] = useState(null); const [driverId, setDriverId] = useState(''); const [busy, setBusy] = useState(false); const [ending, setEnding] = useState(false);
  const active = trip.status === 'EM_TRANSITO';
  const started = ['EM_TRANSITO', 'CONCLUIDA', 'ENCERRADA'].includes(trip.status);
  const loadDetails = useCallback(async () => {
    try {
      const [loads, stops, positions, events, proofs] = await Promise.all([
        api(`/api/viagens/${trip.id}/cargas`, { token: session.token }), api(`/api/viagens/${trip.id}/paradas`, { token: session.token }),
        started ? api(`/api/viagens/${trip.id}/posicoes`, { token: session.token }) : Promise.resolve([]),
        started ? api(`/api/viagens/${trip.id}/ocorrencias`, { token: session.token }) : Promise.resolve([]),
        started ? api(`/api/viagens/${trip.id}/comprovantes-entrega`, { token: session.token }) : Promise.resolve([]),
      ]);
      setDetails({ loads: loads || [], stops: stops || [], positions: positions || [], events: events || [], proofs: proofs || [] });
    } catch (e) { showNotice(e.message, 'error'); setDetails(d => d || { loads: [], stops: [], positions: [], events: [], proofs: [] }); }
  }, [trip.id, session.token, started]);
  useEffect(() => { if (expanded) loadDetails(); }, [expanded, loadDetails, trip.status, trip.motorista?.id]);
  useEffect(() => { if (!expanded || !active) return; const timer = setInterval(loadDetails, 15000); return () => clearInterval(timer); }, [expanded, active, loadDetails]);
  async function action(label, path, body, confirmText) {
    if (confirmText && !window.confirm(confirmText)) return;
    setBusy(true);
    try { await api(path, { token: session.token, method: 'POST', ...(body ? { body: JSON.stringify(body) } : {}) }); showNotice(label); await refresh(); await loadDetails(); }
    catch (e) { showNotice(e.message, 'error'); await refresh(); }
    finally { setBusy(false); }
  }
  const { loads = [], stops = [], positions = [], events = [], proofs = [] } = details || {};
  async function copyTrackingLink(load) {
    try {
      const { codigo } = await api(`/api/cargas/${load.id}/rastreio`, { token: session.token });
      const url = `${window.location.origin}/rastreio/${codigo}`;
      try { await navigator.clipboard.writeText(url); showNotice(`Link de rastreio de "${load.descricao}" copiado. Envie ao destinatário.`); }
      catch { window.prompt('Copie o link de rastreio:', url); }
    } catch (e) { showNotice(e.message, 'error'); }
  }
  const allLoaded = loads.length > 0 && loads.every(c => c.status === 'CARREGADA');
  const assigned = Boolean(trip.motorista?.id);
  const canCancel = ['PENDENTE', 'ALOCADA'].includes(trip.status);
  const delivered = loads.filter(c => c.status === 'ENTREGUE').length;
  const eligibleDrivers = (data.motoristas || []).filter(m => m.ativo && m.disponivel && CNH_OK_CAMINHAO.includes(m.cnhCategoria) && m.cnhValidade >= todayIso());
  const steps = [
    { label: 'Planejada', done: trip.status !== 'PENDENTE' },
    { label: 'Carregada', done: allLoaded || started },
    { label: 'Motorista', done: assigned },
    { label: 'Em trânsito', done: started },
    { label: 'Concluída', done: trip.status === 'CONCLUIDA' },
  ];
  return <article className={`trip-card ${expanded ? 'expanded' : ''}`}>
    <button className="trip-card-summary" onClick={onToggle} aria-expanded={expanded}><div className="trip-symbol"><Route size={20} /></div><div className="trip-main"><div className="trip-id-line"><b>{tripCode(trip.id)}</b><StatusBadge value={trip.status} /></div><small>{trip.caminhao?.placa ? `${formatPlate(trip.caminhao.placa)} · ` : ''}{trip.motorista?.nome || (trip.status === 'CANCELADA' ? 'Cancelada' : 'Sem motorista')} · criada em {brDate(trip.dataSolicitacao)}</small></div><div className="trip-numbers"><span><b>{trip.distanciaKm ? brNumber(trip.distanciaKm) : '—'}</b><small>km de rota</small></span><span><b>{trip.dataPrevista ? brDate(trip.dataPrevista) : '—'}</b><small>previsão</small></span></div><ChevronDown size={18} className="trip-chevron" /></button>
    {expanded && <div className="trip-expanded">
      {!['CANCELADA', 'ENCERRADA'].includes(trip.status) && <div className="trip-flow">{steps.map((s, i) => <FlowStep key={s.label} label={s.label} completed={s.done} active={s.done || (i > 0 && steps[i - 1].done)} />)}</div>}
      {trip.observacao && <div className="trip-note"><b>Observação:</b> {trip.observacao}</div>}
      {details && stops.some(s => s.alertaRestricao) && trip.status !== 'CANCELADA' && <div className="inline-note restriction-note"><AlertCircle size={16} /><span><b>A HERE apontou restrição de circulação para este caminhão em {stops.filter(s => s.alertaRestricao).length} trecho(s).</b> Veja o detalhe nas paradas ao lado. Antes de despachar, avalie trocar por um veículo menor (VUC), mudar o horário ou combinar a entrega com o cliente — circular em desacordo com a restrição gera multa.</span></div>}
      {details && stops.some(s => s.avisoHorario && s.status !== 'CONCLUIDA') && ['ALOCADA', 'EM_TRANSITO'].includes(trip.status) && <div className="inline-note restriction-note"><Clock3 size={16} /><span><b>{stops.filter(s => s.avisoHorario && s.status !== 'CONCLUIDA').length} entrega(s) chegam fora do horário de recebimento do cliente.</b> As previsões já incluem a espera até a abertura. O despacho continua liberado: o motorista decide onde aguardar.</span></div>}
      {!details ? <LoadingBlock /> : <div className="trip-detail-grid"><div>
        <h3>Cargas <span>{started ? `${delivered}/${loads.length} entregues` : loads.length}</span></h3>
        {loads.length ? <div className="load-table">{loads.map(c => <div key={c.id} className="load-row"><span className="load-dot" /><span><b>{c.descricao}</b><small>{c.cliente?.nome} · {c.enderecoEntrega?.cidade || c.cliente?.endereco?.cidade} · {brNumber(c.pesoTotalKg)} kg</small></span><StatusBadge value={c.status} />{trip.status !== 'CANCELADA' && <button className="icon-button small" title="Copiar link de rastreio para o destinatário" aria-label="Copiar link de rastreio" onClick={() => copyTrackingLink(c)}><Link2 size={14} /></button>}</div>)}</div>
          : <p className="muted small-text">{trip.status === 'CANCELADA' ? 'As cargas desta viagem voltaram para a fila.' : 'Nenhuma carga vinculada.'}</p>}
        {trip.status === 'ALOCADA' && <div className="next-action">
          {!allLoaded ? <><p><b>Próximo passo:</b> conferir e carregar as cargas no caminhão {formatPlate(trip.caminhao?.placa)}.</p><button className="button primary" disabled={busy || !loads.length} onClick={() => action('Carregamento conferido. Agora escale o motorista.', `/api/viagens/${trip.id}/carregamento`)}><ClipboardCheck size={16} /> Confirmar carregamento</button></>
            : <><p><b>{assigned ? 'Pronta para sair.' : 'Próximo passo:'}</b> {assigned ? `Motorista: ${trip.motorista.nome}. Você ainda pode trocar antes de despachar.` : 'escalar o motorista (CNH C, D ou E, dentro da validade).'}</p>
              <div className="assign-driver"><select value={driverId} onChange={e => setDriverId(e.target.value)} aria-label="Motorista"><option value="">{eligibleDrivers.length ? (assigned ? 'Trocar motorista…' : 'Selecione o motorista…') : 'Nenhum motorista apto disponível'}</option>{eligibleDrivers.map(m => <option key={m.id} value={m.id}>{m.nome} · CNH {m.cnhCategoria}{(data.motoristas_acessos || {})[m.id] ? '' : ' · sem acesso ao app'}</option>)}</select><button className="button secondary" disabled={busy || !driverId} onClick={() => { action(assigned ? 'Motorista trocado.' : 'Motorista escalado.', `/api/viagens/${trip.id}/motorista`, { motoristaId: Number(driverId) }); setDriverId(''); }}><UserRound size={16} /> {assigned ? 'Trocar' : 'Escalar'}</button></div>
              {assigned && <button className="button primary" disabled={busy} onClick={() => action('Viagem despachada. O motorista já vê a rota no app.', `/api/viagens/${trip.id}/despachar`, null, `Despachar ${tripCode(trip.id)} com ${trip.motorista.nome}? Depois disso a viagem não pode mais ser cancelada.`)}><Navigation size={16} /> Despachar caminhão</button>}</>}
        </div>}
        {trip.status === 'PENDENTE' && <div className="inline-note"><AlertCircle size={16} /> Esta viagem não chegou a ser planejada. Cancele-a para liberar a lista.</div>}
        {canCancel && <button className="text-danger" disabled={busy} onClick={() => action('Viagem cancelada. Cargas, caminhão e motorista foram liberados.', `/api/viagens/${trip.id}/cancelar`, null, `Cancelar ${tripCode(trip.id)}? As cargas voltam para a fila e o caminhão e o motorista ficam livres.`)}><X size={15} /> Cancelar viagem</button>}
        {active && <button className="text-danger" disabled={busy} onClick={() => setEnding(true)}><X size={15} /> Encerrar viagem antes do fim</button>}
        {ending && <EndTripModal trip={trip} onClose={() => setEnding(false)} onConfirm={async body => { await action('Viagem encerrada. Cargas não entregues voltaram para a fila.', `/api/viagens/${trip.id}/encerrar`, body); setEnding(false); }} busy={busy} />}
        {proofs.length > 0 && <ProofList proofs={proofs} session={session} />}
        {events.length > 0 && <><h3 className="history-title">Histórico</h3><ul className="history">{events.map(o => <li key={o.id}><span>{brDateTime(o.registradaEm)}{o.autor ? ` · ${o.autor}` : ''}</span>{o.descricao}</li>)}</ul></>}
      </div><div><div className="route-panel-header"><h3>Rota e rastreamento</h3>{active && <span className="live-label"><i /> Ao vivo</span>}</div>{stops.length ? <><MapView stops={stops} positions={positions} className="trip-map" /><div className="stop-list">{stops.map(stop => <div key={stop.id} className="stop-item"><span className={`stop-number ${stop.status === 'CONCLUIDA' ? 'done' : ''}`}>{stop.status === 'CONCLUIDA' ? <Check size={12} /> : stop.ordem}</span><span><b>{stop.tipo === 'RETORNO_CD' ? 'Retorno ao centro de distribuição' : `Entrega · ${stop.carga?.descricao || `Carga #${stop.carga?.id}`}`}</b><small>{stop.endereco}{stop.previsaoChegada && stop.status !== 'CONCLUIDA' ? ` · previsão ${brDateTime(stop.previsaoChegada)}` : ''}{stop.chegadaEm ? ` · concluída ${brDateTime(stop.chegadaEm)}` : ''}</small>{stop.alertaRestricao && <small className="stop-alert"><AlertCircle size={12} /> {stop.alertaRestricao}</small>}{stop.avisoHorario && stop.status !== 'CONCLUIDA' && <small className="stop-alert"><Clock3 size={12} /> {stop.avisoHorario}</small>}</span><StatusBadge value={stop.status} /></div>)}</div></> : <div className="route-placeholder"><MapPin size={22} /><span>{trip.status === 'CANCELADA' ? 'Viagem cancelada; a rota foi descartada.' : 'A rota aparece após o planejamento.'}</span></div>}
        {active && <div className="gps-caption"><Activity size={15} /> {positions.length ? `${positions.length} posições recebidas · última ${brDateTime(positions.at(-1)?.recebidaEm)}` : 'Aguardando a primeira posição do motorista.'}</div>}
      </div></div>}
    </div>}
  </article>;
}
function EndTripModal({ trip, onClose, onConfirm, busy }) {
  const [motivo, setMotivo] = useState(''); const [manutencao, setManutencao] = useState(false);
  return <div className="modal-backdrop"><section className="modal-card delivery-modal" role="dialog" aria-modal="true" aria-label="Encerrar viagem"><div className="modal-header"><div><p className="eyebrow">{tripCode(trip.id)} · EM TRÂNSITO</p><h2>Encerrar viagem antes do fim</h2><small>Use em caso de quebra, acidente ou despacho errado. O que já foi entregue continua entregue; as demais cargas voltam para a fila para serem planejadas de novo.</small></div><button className="icon-button" aria-label="Fechar" onClick={onClose}><X size={19} /></button></div>
    <form className="entity-form" onSubmit={e => { e.preventDefault(); onConfirm({ motivo: motivo.trim(), caminhaoEmManutencao: manutencao }); }}>
      <Field label="Motivo (fica registrado no histórico)" wide><input required maxLength={500} value={motivo} onChange={e => setMotivo(e.target.value)} placeholder="Ex.: pane mecânica na rodovia" /></Field>
      <label className="toggle-field"><span><b>Enviar o caminhão para manutenção</b><small>Ele fica fora do planejamento até alguém mudar a situação no cadastro.</small></span><input type="checkbox" checked={manutencao} onChange={e => setManutencao(e.target.checked)} /></label>
      <div className="modal-footer"><button type="button" className="button secondary" onClick={onClose}>Voltar</button><button className="button primary danger" disabled={busy || !motivo.trim()}>{busy ? <span className="spinner" /> : 'Encerrar viagem'}</button></div>
    </form>
  </section></div>;
}
function FlowStep({ label, active, completed }) { return <div className={`flow-step ${active ? 'active' : ''} ${completed ? 'completed' : ''}`}><span>{completed ? <Check size={12} /> : <i />}</span><small>{label}</small></div>; }

function MapView({ stops = [], positions = [], className = '' }) {
  const plannedPaths = stops.flatMap(stop => {
    if (!stop.polylineTrecho) return [];
    try { const decoded = decodePolyline(stop.polylineTrecho).polyline; return decoded?.length ? [decoded.map(([lat, lng]) => [lat, lng])] : []; }
    catch { return []; }
  });
  const points = [...positions, ...stops, ...plannedPaths.flat().map(([latitude, longitude]) => ({ latitude, longitude }))].map(p => [Number(p.latitude), Number(p.longitude)]).filter(([lat, lng]) => Number.isFinite(lat) && Number.isFinite(lng));
  const center = points[0] || [-23.5505, -46.6333];
  return <div className={`map-wrap ${className}`}><MapContainer center={center} zoom={points.length > 1 ? 8 : 11} scrollWheelZoom={false}>
    <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
    {plannedPaths.map((path, index) => <Polyline key={`route${index}`} positions={path} pathOptions={{ color: '#737373', weight: 3, opacity: 0.8, dashArray: '7 5' }} />)}
    {stops.map((stop, index) => Number.isFinite(Number(stop.latitude)) && <Marker key={`s${stop.id || index}`} position={[Number(stop.latitude), Number(stop.longitude)]} icon={markerIcon(stop.tipo === 'RETORNO_CD' ? 'cd' : stop.status === 'CONCLUIDA' ? 'done' : 'stop')}><Tooltip>{stop.tipo === 'RETORNO_CD' ? 'Retorno ao CD' : `Parada ${stop.ordem || index + 1}`}</Tooltip></Marker>)}
    {positions.length > 0 && <><Polyline positions={positions.map(p => [Number(p.latitude), Number(p.longitude)])} pathOptions={{ color: '#f25c05', weight: 4, opacity: 0.9 }} /><Marker position={[Number(positions.at(-1).latitude), Number(positions.at(-1).longitude)]} icon={markerIcon('driver')}><Tooltip>Última posição</Tooltip></Marker></>}
    {points.length > 1 && <FitBounds points={points} />}
  </MapContainer><div className="map-legend"><span><i className="legend-route" /> Rota</span><span><i className="legend-driver" /> GPS</span><span><i className="legend-stop" /> Paradas</span><span><i className="legend-done" /> Feitas</span></div></div>;
}
function markerIcon(kind) { const symbol = kind === 'driver' ? 'D' : kind === 'cd' ? 'CD' : kind === 'done' ? '✓' : '•'; return L.divIcon({ className: `map-marker marker-${kind}`, html: `<span>${symbol}</span>`, iconSize: [30, 30], iconAnchor: [15, 15] }); }
function FitBounds({ points }) { const map = useMap(); useEffect(() => { if (points.length) map.fitBounds(points, { padding: [24, 24], maxZoom: 13 }); }, [map, points.length]); return null; }

function DriverApp({ session, onLogout }) {
  const [trip, setTrip] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState('');
  const [gpsOn, setGpsOn] = useState(false); const [location, setLocation] = useState(null); const [history, setHistory] = useState([]); const [busy, setBusy] = useState(false); const [message, setMessage] = useState(''); const [deliveryOpen, setDeliveryOpen] = useState(false); const watchRef = useRef(null); const lastSendRef = useRef(0);
  const refresh = useCallback(async () => {
    setLoading(true); setError('');
    try { const result = await api('/api/motorista/viagem-atual', { token: session.token }); setTrip(result); if (result?.ultimaPosicao) setLocation(result.ultimaPosicao); }
    catch (e) { setError(e.message); if (/sessão|credenciais/i.test(e.message)) onLogout(); }
    finally { setLoading(false); }
  }, [session.token]);
  useEffect(() => { refresh(); return () => { if (watchRef.current != null) navigator.geolocation?.clearWatch(watchRef.current); }; }, [refresh]);
  function stopGps() { if (watchRef.current != null) navigator.geolocation?.clearWatch(watchRef.current); watchRef.current = null; setGpsOn(false); }
  function startGps() {
    if (!navigator.geolocation) { setMessage('Este navegador não oferece localização GPS.'); return; }
    setMessage('Solicitando acesso à localização…'); setGpsOn(true);
    watchRef.current = navigator.geolocation.watchPosition(async position => {
      setLocation({ latitude: position.coords.latitude, longitude: position.coords.longitude, capturadaEm: new Date(position.timestamp).toISOString() });
      if (Date.now() - lastSendRef.current < 15000) return;
      lastSendRef.current = Date.now();
      try {
        await api('/api/motorista/posicao', { token: session.token, method: 'POST', body: JSON.stringify({ latitude: position.coords.latitude, longitude: position.coords.longitude, precisaoMetros: position.coords.accuracy, capturadaEm: new Date(position.timestamp).toISOString() }) });
        setHistory(current => [...current, { latitude: position.coords.latitude, longitude: position.coords.longitude, recebidaEm: new Date().toISOString() }]); setMessage('Localização compartilhada com a logística.');
      } catch (e) { setMessage(e.message); }
    }, err => { setMessage(err.code === 1 ? 'Permita a localização para compartilhar sua posição.' : 'Não foi possível obter a localização. Verifique o sinal GPS.'); stopGps(); }, { enableHighAccuracy: true, maximumAge: 10000, timeout: 20000 });
  }
  /** Lê o GPS agora e envia, para a confirmação não esbarrar em "posição antiga" quando o caminhão está parado. */
  function sendFreshPosition() {
    return new Promise((resolve, reject) => {
      if (!navigator.geolocation) { reject(new Error('Este navegador não oferece localização GPS.')); return; }
      navigator.geolocation.getCurrentPosition(async position => {
        const body = { latitude: position.coords.latitude, longitude: position.coords.longitude, precisaoMetros: position.coords.accuracy, capturadaEm: new Date(position.timestamp).toISOString() };
        setLocation({ latitude: body.latitude, longitude: body.longitude, capturadaEm: body.capturadaEm });
        try { await api('/api/motorista/posicao', { token: session.token, method: 'POST', body: JSON.stringify(body) }); lastSendRef.current = Date.now(); resolve(); }
        catch (e) { if (/repetida|atrasada/i.test(e.message)) resolve(); else reject(e); }
      }, err => reject(new Error(err.code === 1 ? 'Permita a localização para confirmar a parada.' : 'Não foi possível obter sua localização agora. Tente em local aberto.')), { enableHighAccuracy: true, maximumAge: 0, timeout: 20000 });
    });
  }
  async function driverAction(path, body, successText) {
    setBusy(true); setMessage('');
    try { await sendFreshPosition(); await api(path, { token: session.token, method: 'POST', ...(body ? { body: JSON.stringify(body) } : {}) }); setMessage(successText); await refresh(); return true; }
    catch (e) { setMessage(e.message); return e.message; }
    finally { setBusy(false); }
  }
  const nextStop = trip?.paradas?.find(p => p.paradaId === trip.proximaParadaId);
  const stops = useMemo(() => trip?.paradas || [], [trip]);
  const mapPositions = history.length ? history : location ? [location] : [];
  async function logout() { stopGps(); try { await api('/api/motorista/logout', { token: session.token, method: 'POST' }); } catch { /* local logout still ends the app session */ } onLogout(); }
  return <div className="driver-shell"><header className="driver-topbar"><div className="side-brand"><Brand /></div><div className="driver-top-right"><span className="driver-identity"><span className="avatar driver-avatar"><UserRound size={17} /></span><b>Área do motorista</b></span><button className="icon-button" title="Sair" onClick={logout}><LogOut size={18} /></button></div></header>
    <main className="driver-content">{loading && !trip ? <LoadingBlock /> : !trip ? <div className="driver-empty"><span className="driver-empty-icon"><Route size={25} /></span><p className="eyebrow">SUA JORNADA</p><h1>Nenhuma viagem<br />em andamento.</h1><p>Quando a logística despachar uma viagem para você, as paradas e orientações aparecerão aqui.</p><button className="button secondary" onClick={refresh}><RefreshCw size={16} /> Atualizar</button>{error && <div className="inline-error">{error}</div>}</div> : <>
      <div className="driver-welcome"><div><p className="eyebrow">VIAGEM V-{String(trip.viagemId).padStart(4, '0')} · EM OPERAÇÃO</p><h1>Boa viagem.</h1><p>Compartilhe sua localização e confirme cada parada quando chegar.</p></div><div className="driver-trip-status"><span className="status-pulse" />Em trânsito</div></div>
      {message && <div className={`driver-message ${/não|falha|erro|permita|inválid/i.test(message) ? 'warning' : ''}`}><Activity size={16} />{message}</div>}
      <div className="driver-layout"><div className="driver-main-column"><section className="driver-panel next-stop-panel"><div className="driver-panel-heading"><span className="next-stop-label"><Navigation size={15} /> PRÓXIMA PARADA</span>{nextStop && <span className="stop-time">Parada {nextStop.ordem}</span>}</div>
        {nextStop ? <><h2>{nextStop.tipo === 'RETORNO_CD' ? 'Voltar ao centro de distribuição' : nextStop.endereco}</h2><p className="next-stop-address">{nextStop.tipo === 'RETORNO_CD' ? 'Sua rota termina na base. Confirme o retorno quando chegar.' : `${nextStop.descricaoCarga || `Carga #${nextStop.cargaId}`} · para ${nextStop.cliente || 'destinatário'}`}</p>{nextStop.alertaRestricao && <div className="driver-message warning"><AlertCircle size={16} />{nextStop.alertaRestricao} Confirme com a logística antes de seguir.</div>}{nextStop.avisoHorario && <div className="driver-message warning"><Clock3 size={16} />{nextStop.avisoHorario} Escolha um local seguro para aguardar.</div>}<div className="next-stop-meta"><span><MapPin size={15} />{nextStop.endereco}</span><span><Clock3 size={15} />Previsão · {brDateTime(nextStop.previsaoChegada)}</span></div>
          {nextStop.tipo === 'ENTREGA' ? <button className="button primary full driver-confirm" disabled={busy} onClick={() => setDeliveryOpen(true)}><CheckCircle2 size={18} /> Registrar entrega</button> : <button className="button primary full driver-confirm" disabled={busy} onClick={() => driverAction('/api/motorista/retorno/confirmar', null, 'Retorno confirmado. A viagem foi encerrada.') }><CheckCircle2 size={18} /> Confirmar retorno ao CD</button>}
          <small className="confirm-hint">Sua localização é lida na hora da confirmação e precisa estar próxima da parada.</small>
        </> : <div className="all-done"><CheckCircle2 size={23} /><b>Rota concluída</b><span>As paradas desta viagem foram finalizadas.</span></div>}
      </section>
      <section className="driver-panel"><div className="driver-panel-heading"><div><h2>Minha rota</h2><p>{stops.length} paradas · sequência planejada</p></div><Route size={19} className="muted-icon" /></div><div className="driver-stop-list">{stops.map(stop => <div className={`driver-stop ${stop.status === 'CONCLUIDA' ? 'completed' : stop.paradaId === trip.proximaParadaId ? 'current' : ''}`} key={stop.paradaId}><div className="driver-stop-rail"><span>{stop.status === 'CONCLUIDA' ? <Check size={13} /> : stop.ordem}</span></div><div className="driver-stop-copy"><div><b>{stop.tipo === 'RETORNO_CD' ? 'Centro de distribuição' : (stop.descricaoCarga || `Carga #${stop.cargaId}`)}</b><span>{stop.status === 'CONCLUIDA' ? 'Concluída' : stop.paradaId === trip.proximaParadaId ? 'Próxima parada' : 'Aguardando'}</span></div><p>{stop.endereco}</p></div></div>)}</div></section></div>
      <div className="driver-side-column"><section className="driver-panel driver-map-panel"><div className="driver-panel-heading"><div><h2>Mapa da rota</h2><p>Paradas planejadas e sua posição</p></div><MapPin size={19} className="muted-icon" /></div><MapView stops={stops} positions={mapPositions} className="driver-map" /><div className="gps-control"><div className="gps-control-info"><span className={`gps-state-dot ${gpsOn ? 'active' : ''}`} /><span><b>{gpsOn ? 'Compartilhando localização' : 'Localização pausada'}</b><small>{location ? `GPS atualizado ${brDateTime(location.capturadaEm)}` : 'Ative para mostrar sua posição à logística.'}</small></span></div>{gpsOn ? <button className="button secondary compact" onClick={stopGps}>Pausar</button> : <button className="button primary compact" onClick={startGps}><Navigation size={15} /> Ativar GPS</button>}</div></section>
        <section className="driver-safety"><ShieldCheck size={19} /><div><b>Você no controle</b><p>Sua localização é compartilhada apenas durante a viagem ativa. Cada entrega precisa da sua confirmação.</p></div></section>
      </div></div></>}
    {deliveryOpen && nextStop && <DeliveryModal stop={nextStop} busy={busy} onClose={() => setDeliveryOpen(false)} onConfirm={async payload => { const result = await driverAction(`/api/motorista/cargas/${nextStop.cargaId}/confirmar-entrega`, payload, 'Entrega registrada. A próxima parada foi liberada.'); if (result === true) setDeliveryOpen(false); return result; }} />}
    </main><footer className="driver-footer">Mobi Frota · Transporte inteligente <span>·</span> Sua sessão é protegida</footer>
  </div>;
}

/* ===================== Sugestão automática de viagens ===================== */
function SuggestionsModal({ session, onClose, refresh, showNotice, onPlanned }) {
  const [result, setResult] = useState(null); const [error, setError] = useState(''); const [creating, setCreating] = useState(null);
  const load = useCallback(async () => {
    setError('');
    try { setResult(await api('/api/viagens/sugestoes', { token: session.token })); }
    catch (e) { setError(e.message); }
  }, [session.token]);
  useEffect(() => { load(); }, [load]);
  async function create(s, index) {
    setCreating(index); setError('');
    try {
      const trip = await api('/api/viagens/planejar', { token: session.token, method: 'POST', body: JSON.stringify({ caminhaoId: s.caminhaoId, cargaIds: s.cargaIds, observacao: 'Criada a partir da sugestão automática.' }) });
      showNotice(`Viagem ${tripCode(trip.id)} planejada com ${s.cargaIds.length} carga(s).`); onPlanned(trip.id);
      await refresh(); await load();
    } catch (e) {
      setError(e.message);
    } finally { setCreating(null); }
  }
  const sugestoes = result?.sugestoes || []; const sobras = result?.naoAlocadas || [];
  return <div className="modal-backdrop"><section className="modal-card planner-modal" role="dialog" aria-modal="true" aria-label="Sugestão de viagens"><div className="modal-header"><div><p className="eyebrow">MONTAGEM AUTOMÁTICA</p><h2>Sugestão de viagens</h2><small>Agrupa as cargas pendentes por proximidade e prazo no caminhão mais aproveitado. Nada é reservado até você criar a viagem.</small></div><button className="icon-button" aria-label="Fechar" onClick={onClose}><X size={19} /></button></div>
    <div className="planner-content">
      {!result && !error && <LoadingBlock />}
      {error && <div className="inline-error"><AlertCircle size={16} />{error}</div>}
      {result && <div className="route-note"><Info size={16} /><span>Critério de proximidade: {result.criterioProximidade}. É uma heurística (boa, não necessariamente ótima); peso, volume, PBT e carroceria já foram checados, e a rota real, a distância entre paradas e os prazos são validados ao criar a viagem.</span></div>}
      {result && !sugestoes.length && <EmptyState icon={Sparkles} title="Nenhuma viagem sugerida" text={sobras.length ? 'Veja abaixo por que as cargas não puderam ser agrupadas.' : 'Não há cargas pendentes.'} />}
      {sugestoes.map((s, i) => <article key={`${s.caminhaoId}-${s.cargaIds.join('-')}`} className="suggestion">
        <div className="suggestion-head"><span className="suggestion-index">{i + 1}</span><div><b>{formatPlate(s.placa)} · {s.carroceria || 'Carroceria'}</b><small>{s.regiao}</small></div>{s.contemCargaAtrasada && <span className="deadline-tag late">tem carga atrasada</span>}</div>
        <ul className="suggestion-loads">{s.cargas.map((c, j) => <li key={s.cargaIds[j]}>{c}</li>)}</ul>
        <div className="suggestion-usage"><UsageBar label="Peso" pct={s.ocupacaoPesoPct} detail={`${brNumber(s.pesoKg)} kg`} /><UsageBar label="Volume" pct={s.ocupacaoVolumePct} detail={`${brNumber(s.volumeM3)} m³`} /></div>
        <div className="suggestion-foot"><small>{s.prazoMaisProximo ? `Prazo mais próximo: ${brDate(s.prazoMaisProximo)}` : 'Sem prazo definido'}</small><button className="button primary compact" disabled={creating !== null} onClick={() => create(s, i)}>{creating === i ? <span className="spinner" /> : <><Route size={14} /> Criar esta viagem</>}</button></div>
      </article>)}
      {sobras.length > 0 && <div className="leftovers"><h3>Não agrupadas ({sobras.length})</h3><ul>{sobras.map(n => <li key={n.cargaId}><b>{n.descricao}</b><span>{n.motivo}</span></li>)}</ul></div>}
      <div className="modal-footer"><button type="button" className="button secondary" onClick={onClose}>Fechar</button><button type="button" className="button secondary" onClick={() => { setResult(null); load(); }}><RefreshCw size={15} /> Recalcular</button></div>
    </div>
  </section></div>;
}
function UsageBar({ label, pct, detail }) { return <div className="usage-bar"><div><span>{label}</span><b>{pct}%</b></div><span className="usage-track"><i style={{ width: `${Math.min(pct, 100)}%` }} /></span><small>{detail}</small></div>; }

/* ===================== Indicadores ===================== */
const SERIES = [{ key: 'noPrazo', label: 'No prazo', color: '#1a1a1a' }, { key: 'atrasadas', label: 'Atrasadas', color: '#f25c05' }];

function IndicatorsPage({ session, showNotice }) {
  const [days, setDays] = useState(30); const [data, setData] = useState(null); const [asTable, setAsTable] = useState(false);
  useEffect(() => { let alive = true; setData(null); api(`/api/indicadores?dias=${days}`, { token: session.token }).then(d => alive && setData(d)).catch(e => { if (alive) { showNotice(e.message, 'error'); setData({ erro: true }); } }); return () => { alive = false; }; }, [days, session.token]);
  const fmt = (v, suffix = '') => v == null ? '—' : `${brNumber(v)}${suffix}`;
  return <div className="page-stack">
    <PageHeader kicker="DESEMPENHO DA OPERAÇÃO" title="Indicadores" description="Pontualidade, aproveitamento da frota e emissões estimadas no período." action={<div className="segmented" role="group" aria-label="Período">{[7, 30, 90].map(d => <button key={d} className={days === d ? 'active' : ''} onClick={() => setDays(d)}>{d} dias</button>)}</div>} />
    {!data ? <LoadingBlock /> : data.erro ? null : <>
      <div className="metric-grid">
        <KpiTile title="Entregas no prazo" value={fmt(data.percentualNoPrazo, '%')} hint={data.entregasComPrazo ? `${data.entregasNoPrazo} de ${data.entregasComPrazo} entregas com prazo` : 'Nenhuma entrega com prazo no período'} />
        <KpiTile title="Atraso médio" value={data.atrasoMedioDias == null ? '—' : `${brNumber(data.atrasoMedioDias)} dia(s)`} hint="Só entre as entregas atrasadas" />
        <KpiTile title="Ocupação média" value={data.ocupacaoPesoMediaPct == null ? '—' : `${brNumber(data.ocupacaoPesoMediaPct)}% · ${brNumber(data.ocupacaoVolumeMediaPct)}%`} hint={`Peso · volume, em ${data.viagensDespachadas} viagem(ns) despachada(s)`} />
        <KpiTile title="Distância por entrega" value={fmt(data.kmPorEntrega, ' km')} hint={data.kmRastreados != null ? `${brNumber(data.kmRastreados)} km rastreados por GPS` : `${brNumber(data.kmPlanejados)} km planejados (sem GPS suficiente)`} />
      </div>
      <section className="panel"><div className="panel-heading"><div><h2>Entregas por dia</h2><p>Últimos {Math.min(days, 31)} dias · {data.entregas} entrega(s) no período{data.serieDiaria.some(d => d.semPrazo) ? ` · ${data.serieDiaria.reduce((a, d) => a + d.semPrazo, 0)} sem prazo definido (fora do gráfico)` : ''}</p></div><button className="button secondary compact" onClick={() => setAsTable(t => !t)}>{asTable ? <><BarChart3 size={14} /> Ver gráfico</> : <><Table2 size={14} /> Ver tabela</>}</button></div>
        <div className="chart-body">{data.entregas === 0 ? <EmptyState icon={BarChart3} title="Sem entregas no período" text="Os indicadores aparecem conforme os motoristas confirmam entregas pelo app." /> : asTable ? <DeliveriesTable serie={data.serieDiaria} /> : <DeliveriesChart serie={data.serieDiaria} />}</div>
      </section>
      <section className="panel co2-panel"><div className="panel-heading"><div className="crud-title"><span className="crud-icon green"><Leaf size={18} /></span><div><h2>Emissões estimadas de CO₂</h2><p>Viagens concluídas no período ({data.viagensConcluidas}).</p></div></div><div className="co2-values"><span><b>{brNumber(data.co2Kg)}</b> kg CO₂</span><span><b>{fmt(data.co2KgPorEntrega)}</b> kg por entrega</span></div></div>
        <div className="assumptions"><Info size={15} /><p><b>Como é calculado:</b> km rodados ÷ consumo médio (km/l) × {brNumber(data.premissas.fatorKgCo2PorLitro)} kg CO₂ por litro. Consumo padrão de {brNumber(data.premissas.consumoPadraoKmL)} km/l quando o caminhão não tem consumo cadastrado{data.premissas.caminhoesSemConsumoInformado ? ` (${data.premissas.caminhoesSemConsumoInformado} caminhão(ões) nessa situação)` : ''}. {data.premissas.observacao} É uma estimativa para acompanhamento, não um inventário oficial de emissões.</p></div>
      </section>
    </>}
  </div>;
}
function KpiTile({ title, value, hint }) { return <div className="metric-card"><div className="metric-top"><span>{title}</span></div><div className="metric-value">{value}</div><p>{hint}</p></div>; }

function DeliveriesChart({ serie }) {
  const [hover, setHover] = useState(null);
  const W = 640, H = 210, padL = 28, padB = 24, padT = 10;
  const max = Math.max(1, ...serie.map(d => d.noPrazo + d.atrasadas));
  const step = (W - padL) / serie.length; const barW = Math.max(4, Math.min(22, step * 0.62));
  const y = v => H - padB - (v / max) * (H - padB - padT);
  const ticks = [...new Set([0, Math.round(max / 2), max])];
  const label = d => parseDate(d).toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' });
  return <div className="chart-wrap">
    <div className="chart-legend">{SERIES.map(s => <span key={s.key}><i style={{ background: s.color }} />{s.label}</span>)}</div>
    <svg viewBox={`0 0 ${W} ${H}`} className="chart-svg" role="img" aria-label="Entregas por dia, no prazo e atrasadas">
      {ticks.map(t => <g key={t}><line x1={padL} x2={W} y1={y(t)} y2={y(t)} className="chart-grid" /><text x={padL - 6} y={y(t) + 3} className="chart-tick" textAnchor="end">{t}</text></g>)}
      {serie.map((d, i) => {
        const x = padL + i * step + (step - barW) / 2; const total = d.noPrazo + d.atrasadas;
        const hOn = (d.noPrazo / max) * (H - padB - padT); const hLate = (d.atrasadas / max) * (H - padB - padT);
        const gap = d.noPrazo && d.atrasadas ? 2 : 0;
        return <g key={d.data}>
          {d.noPrazo > 0 && <path d={barPath(x, H - padB - hOn, barW, hOn, !d.atrasadas)} fill={SERIES[0].color} />}
          {d.atrasadas > 0 && <path d={barPath(x, H - padB - hOn - hLate, barW, Math.max(0, hLate - gap), true)} fill={SERIES[1].color} />}
          {(i % Math.ceil(serie.length / 8) === 0 || i === serie.length - 1) && <text x={x + barW / 2} y={H - 7} className="chart-tick" textAnchor="middle">{label(d.data)}</text>}
          <rect x={padL + i * step} y={padT} width={step} height={H - padB - padT} fill="transparent" onMouseEnter={() => setHover({ d, x: (padL + i * step + step / 2) / W, total })} onMouseLeave={() => setHover(null)} />
        </g>;
      })}
      <line x1={padL} x2={W} y1={H - padB} y2={H - padB} className="chart-axis" />
    </svg>
    {hover && <div className="chart-tooltip" style={{ left: `${Math.min(Math.max(hover.x * 100, 12), 88)}%` }}><b>{parseDate(hover.d.data).toLocaleDateString('pt-BR', { weekday: 'short', day: '2-digit', month: '2-digit' })}</b><span><i style={{ background: SERIES[0].color }} />No prazo <b>{hover.d.noPrazo}</b></span><span><i style={{ background: SERIES[1].color }} />Atrasadas <b>{hover.d.atrasadas}</b></span>{hover.d.semPrazo > 0 && <span className="muted">Sem prazo: {hover.d.semPrazo}</span>}</div>}
  </div>;
}
/** Barra com topo arredondado (4px) só no segmento de cima; base reta no eixo. */
function barPath(x, y, w, h, roundTop) {
  if (h <= 0) return '';
  const r = roundTop ? Math.min(4, w / 2, h) : 0;
  return `M${x},${y + h} L${x},${y + r} Q${x},${y} ${x + r},${y} L${x + w - r},${y} Q${x + w},${y} ${x + w},${y + r} L${x + w},${y + h} Z`;
}
function DeliveriesTable({ serie }) {
  const rows = serie.filter(d => d.noPrazo + d.atrasadas + d.semPrazo > 0);
  return <div className="table-wrap"><table><thead><tr><th>Dia</th><th>No prazo</th><th>Atrasadas</th><th>Sem prazo</th></tr></thead><tbody>{rows.map(d => <tr key={d.data}><td>{brDate(d.data)}</td><td>{d.noPrazo}</td><td>{d.atrasadas}</td><td>{d.semPrazo}</td></tr>)}</tbody></table></div>;
}

/* ===================== Comprovantes (logística) ===================== */
function ProofList({ proofs, session }) {
  return <><h3 className="history-title">Comprovantes de entrega</h3><div className="proof-list">{proofs.map(p => <ProofItem key={p.id} proof={p} session={session} />)}</div></>;
}
function ProofItem({ proof, session }) {
  const [images, setImages] = useState({}); const [error, setError] = useState('');
  useEffect(() => () => Object.values(images).forEach(u => URL.revokeObjectURL(u)), [images]);
  async function show(tipo) {
    if (images[tipo]) { setImages(({ [tipo]: url, ...rest }) => { URL.revokeObjectURL(url); return rest; }); return; }
    try { const url = await apiBlobUrl(`/api/comprovantes/${proof.id}/${tipo}`, { token: session.token }); setImages(i => ({ ...i, [tipo]: url })); }
    catch (e) { setError(e.message); }
  }
  return <div className="proof-item">
    <div className="proof-main"><b>{proof.cargaDescricao}</b><small>Recebido por {proof.nomeRecebedor || '—'}{proof.documentoRecebedorMascarado ? ` · doc. ${proof.documentoRecebedorMascarado}` : ''} · {brDateTime(proof.entregueEm)}{proof.distanciaMetros != null ? ` · GPS a ${brNumber(proof.distanciaMetros)} m do ponto` : ''}</small>{proof.observacao && <small>Obs.: {proof.observacao}</small>}</div>
    <div className="proof-actions">{proof.temAssinatura && <button className="button secondary compact" onClick={() => show('assinatura')}><Pencil size={13} /> {images.assinatura ? 'Ocultar' : 'Assinatura'}</button>}{proof.temFoto && <button className="button secondary compact" onClick={() => show('foto')}><Camera size={13} /> {images.foto ? 'Ocultar' : 'Foto'}</button>}</div>
    {error && <small className="text-warn">{error}</small>}
    {(images.assinatura || images.foto) && <div className="proof-images">{images.assinatura && <img src={images.assinatura} alt={`Assinatura de ${proof.nomeRecebedor}`} className="proof-signature" />}{images.foto && <img src={images.foto} alt="Foto da mercadoria ou canhoto" className="proof-photo" />}</div>}
  </div>;
}

/* ===================== Registro de entrega (motorista) ===================== */
function SignaturePad({ onChange }) {
  const canvasRef = useRef(null); const drawing = useRef(false); const [empty, setEmpty] = useState(true);
  useEffect(() => {
    const canvas = canvasRef.current; const ratio = window.devicePixelRatio || 1; const rect = canvas.getBoundingClientRect();
    canvas.width = rect.width * ratio; canvas.height = rect.height * ratio;
    const ctx = canvas.getContext('2d'); ctx.scale(ratio, ratio); ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, rect.width, rect.height);
    ctx.lineWidth = 2.2; ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.strokeStyle = '#111111';
  }, []);
  const point = e => { const r = canvasRef.current.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
  function start(e) { e.preventDefault(); canvasRef.current.setPointerCapture(e.pointerId); drawing.current = true; const ctx = canvasRef.current.getContext('2d'); const [x, y] = point(e); ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + 0.1, y + 0.1); ctx.stroke(); }
  function move(e) { if (!drawing.current) return; const ctx = canvasRef.current.getContext('2d'); const [x, y] = point(e); ctx.lineTo(x, y); ctx.stroke(); }
  function end() { if (!drawing.current) return; drawing.current = false; setEmpty(false); onChange(canvasRef.current.toDataURL('image/png')); }
  function clear() { const c = canvasRef.current; const ctx = c.getContext('2d'); const r = c.getBoundingClientRect(); ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, r.width, r.height); setEmpty(true); onChange(''); }
  return <div className="signature-pad"><canvas ref={canvasRef} onPointerDown={start} onPointerMove={move} onPointerUp={end} onPointerCancel={end} onPointerLeave={end} aria-label="Área para assinatura" />{empty && <span className="signature-hint">Peça ao recebedor para assinar aqui</span>}<button type="button" className="text-button" onClick={clear}><Eraser size={14} /> Limpar</button></div>;
}

/** Reduz a foto no próprio celular (máx. 1280 px, JPEG) antes de enviar: menos dados móveis e dentro do limite da API. */
function compressPhoto(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file); const img = new Image();
    img.onload = () => { const scale = Math.min(1, 1280 / Math.max(img.width, img.height)); const c = document.createElement('canvas'); c.width = Math.round(img.width * scale); c.height = Math.round(img.height * scale); c.getContext('2d').drawImage(img, 0, 0, c.width, c.height); URL.revokeObjectURL(url); resolve(c.toDataURL('image/jpeg', 0.72)); };
    img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('Não foi possível ler a foto. Tente outra.')); };
    img.src = url;
  });
}

function DeliveryModal({ stop, busy, onClose, onConfirm }) {
  const [nome, setNome] = useState(''); const [documento, setDocumento] = useState(''); const [obs, setObs] = useState(''); const [assinatura, setAssinatura] = useState(''); const [foto, setFoto] = useState(''); const [error, setError] = useState('');
  async function pickPhoto(e) { const file = e.target.files?.[0]; if (!file) return; try { setFoto(await compressPhoto(file)); } catch (err) { setError(err.message); } }
  async function submit(e) {
    e.preventDefault(); setError('');
    if (!assinatura) { setError('Colete a assinatura do recebedor.'); return; }
    const result = await onConfirm({ nomeRecebedor: nome.trim(), documentoRecebedor: digitsOnly(documento) || null, observacao: obs.trim() || null, assinatura, foto: foto || null });
    if (result !== true) setError(result);
  }
  return <div className="modal-backdrop"><section className="modal-card delivery-modal" role="dialog" aria-modal="true" aria-label="Registrar entrega"><div className="modal-header"><div><p className="eyebrow">PARADA {stop.ordem}</p><h2>Registrar entrega</h2><small>{stop.descricaoCarga} · {stop.cliente}</small></div><button className="icon-button" aria-label="Fechar" onClick={onClose}><X size={19} /></button></div>
    <form className="entity-form" onSubmit={submit}>
      <Field label="Nome de quem recebeu" wide><input required maxLength={100} value={nome} onChange={e => setNome(e.target.value)} autoComplete="off" /></Field>
      <Field label="Documento (opcional)" hint="Só números. Fica mascarado para a logística."><input inputMode="numeric" maxLength={18} value={documento} onChange={e => setDocumento(e.target.value)} autoComplete="off" /></Field>
      <Field label="Observação (opcional)"><input maxLength={500} value={obs} onChange={e => setObs(e.target.value)} placeholder="Ex.: deixado na portaria" /></Field>
      <Field label="Assinatura do recebedor" wide group><SignaturePad onChange={setAssinatura} /></Field>
      <Field label="Foto da mercadoria ou do canhoto (opcional)" wide group hint="Fotografe a carga entregue ou o canhoto assinado, não a pessoa."><div className="photo-picker">{foto ? <><img src={foto} alt="Prévia da foto" /><button type="button" className="text-button" onClick={() => setFoto('')}><X size={14} /> Remover</button></> : <label className="button secondary"><Camera size={15} /> Tirar foto<input type="file" accept="image/*" capture="environment" onChange={pickPhoto} hidden /></label>}</div></Field>
      <p className="privacy-note"><ShieldCheck size={14} /> Nome, documento, assinatura e foto são usados apenas como comprovante desta entrega.</p>
      {error && <div className="inline-error form-error"><AlertCircle size={16} />{error}</div>}
      <div className="modal-footer"><button type="button" className="button secondary" onClick={onClose}>Cancelar</button><button className="button primary" disabled={busy || !nome.trim()}>{busy ? <span className="spinner" /> : <><CheckCircle2 size={16} /> Confirmar entrega</>}</button></div>
    </form>
  </section></div>;
}

/* ===================== Rastreio público (destinatário) ===================== */
const TRACK_STEPS = [['RECEBIDO', 'Pedido recebido'], ['PROGRAMADA', 'Programada'], ['EM_ROTA', 'A caminho'], ['ENTREGUE', 'Entregue']];
function PublicTracking({ code }) {
  const [info, setInfo] = useState(null); const [error, setError] = useState('');
  const load = useCallback(async () => { try { setInfo(await api(`/api/publico/rastreio/${code}`)); setError(''); } catch (e) { setError(e.message); } }, [code]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => { if (info?.etapa !== 'EM_ROTA') return; const t = setInterval(load, 60000); return () => clearInterval(t); }, [info?.etapa, load]);
  const current = TRACK_STEPS.findIndex(s => s[0] === info?.etapa);
  return <main className="tracking-page"><div className="auth-brand"><Brand tagline="Rastreio de entrega" /></div>
    <section className="auth-card tracking-card">
      {!info && !error && <LoadingBlock />}
      {error && <><h1>Rastreio indisponível</h1><p className="auth-copy">{error}</p></>}
      {info && <>
        <p className="eyebrow">ENTREGA PARA {info.destino?.toUpperCase()}</p><h1>{info.titulo}</h1><p className="auth-copy">{info.detalhe}</p>
        <ol className="track-steps">{TRACK_STEPS.map(([id, label], i) => <li key={id} className={i < current ? 'done' : i === current ? 'current' : ''}><span>{i < current ? <Check size={12} /> : i + 1}</span>{label}</li>)}</ol>
        <dl className="track-facts">
          {info.etapa === 'EM_ROTA' && <><dt>Previsão de chegada</dt><dd>{info.previsaoChegada ? brDateTime(info.previsaoChegada) : '—'}</dd></>}
          {info.distanciaAproximadaKm != null && <><dt>Distância aproximada</dt><dd>cerca de {info.distanciaAproximadaKm} km (em linha reta)</dd></>}
          {info.entregueEm && <><dt>Entregue em</dt><dd>{brDateTime(info.entregueEm)}</dd></>}
          {info.prazoEntrega && <><dt>Prazo combinado</dt><dd>{brDate(info.prazoEntrega)}</dd></>}
          <dt>Atualizado</dt><dd>{brDateTime(info.atualizadoEm)}</dd>
        </dl>
        <p className="privacy-note"><ShieldCheck size={14} /> Por segurança, não mostramos a localização exata do veículo nem detalhes da carga.</p>
      </>}
    </section>
    <footer className="auth-footer">Mobi Frota <span>·</span> Este link é pessoal; não o compartilhe publicamente.</footer>
  </main>;
}

function LoadingBlock() { return <div className="loading-block"><span className="spinner" /> Carregando informações…</div>; }

export default App;
