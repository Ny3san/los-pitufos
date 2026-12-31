// The two pages of staff.js. Everything a player wrote goes in through textContent, never as HTML.
const HEAD = title => `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><meta name="robots" content="noindex">
<title>${title}</title><style nonce="NONCE">
:root { color-scheme: dark; --back: #17131f; --card: #211b2c; --line: #3a3048; --text: #ece7f4; --soft: #ada2bf; --accent: #c49bff; --bad: #ff8086; --good: #7fdca4 }
* { box-sizing: border-box }
[hidden] { display: none !important }
body { margin: 0; background: var(--back); color: var(--text); font: 15px/1.5 system-ui, sans-serif }
main { max-width: 860px; margin: 0 auto; padding: 28px 16px 60px }
header { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 14px; margin-bottom: 20px }
h1 { font-size: 22px; margin: 0; flex: 1 }
h2 { font-size: 16px; margin: 30px 0 10px }
h2 span { color: var(--soft); font-weight: 400 }
p { margin: 8px 0 } .soft { color: var(--soft) } .small { font-size: 13px }
input, textarea, select { width: 100%; font: inherit; color: inherit; background: var(--back); border: 1px solid var(--line); border-radius: 8px; padding: 9px 11px }
textarea { min-height: 96px; resize: vertical } label { display: block; margin: 14px 0 4px }
button, .button { font: inherit; color: var(--text); background: none; border: 1px solid var(--line); border-radius: 8px; padding: 7px 14px; cursor: pointer; text-decoration: none; display: inline-block }
button:hover, .button:hover { border-color: var(--accent) } button:disabled { opacity: .5; cursor: default }
button.main, .button.main { background: var(--accent); border-color: var(--accent); color: #1b1228; font-weight: 600 }
button.bad { border-color: var(--bad); color: var(--bad) } button.bad.main { background: var(--bad); color: #2a0d10 }
:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px }
ul { list-style: none; margin: 0; padding: 0 }
li, .card { background: var(--card); border: 1px solid var(--line); border-radius: 10px; padding: 12px 14px; margin-bottom: 8px }
.row { display: flex; align-items: center; gap: 12px } .row > div { flex: 1; min-width: 0; overflow-wrap: anywhere }
.row img { width: 40px; height: 40px; border-radius: 6px; image-rendering: pixelated; background: var(--line) }
.buttons { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px } a { color: var(--accent) }
.appeal { border-left: 3px solid var(--accent); padding-left: 10px; margin: 10px 0 0; white-space: pre-wrap; overflow-wrap: anywhere }
dialog { width: min(440px, calc(100vw - 32px)); background: var(--card); color: inherit; border: 1px solid var(--line); border-radius: 12px; padding: 20px }
dialog::backdrop { background: #0009 } dialog h2 { margin: 0 0 6px } .error { color: var(--bad) }
@media (max-width: 480px) { .row { flex-wrap: wrap } .row > button { width: 100% } }
</style></head><body><main>`;

const TOOLS = `
const $ = id => document.getElementById(id);
const el = (tag, text, name) => { const e = document.createElement(tag); if (text) e.textContent = text; if (name) e.className = name; return e; };
const date = ms => new Date(ms).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' });
async function post(path, body) {
    const r = await fetch(path, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) }).catch(() => null);
    return !r ? 'Sem conexão.' : r.ok ? null : (await r.json().catch(() => ({}))).error || 'Erro ' + r.status;
}`;

export const PANEL = HEAD('Painel de Staff') + `
<header><h1>Painel de Staff</h1><span id="me" class="soft"></span><button id="out" hidden>Sair</button></header>
<div id="login" class="card" hidden><p id="why">Entre com a sua conta do Discord. Só contas da lista da staff têm acesso.</p><p><a class="button main" href="/staff/login">Entrar com Discord</a></p></div>
<div id="panel" hidden>
<input id="search" type="search" placeholder="Buscar nick, UUID ou Discord" aria-label="Buscar nick, UUID ou Discord">
<p id="trouble" class="error" role="status"></p>
<h2>Com o client aberto <span id="count"></span></h2><ul id="players"></ul>
<h2>Sanções <span id="blocked"></span></h2><ul id="sanctions"></ul></div>
<dialog id="ask" aria-labelledby="title"><h2 id="title"></h2><p id="what" class="soft"></p>
<div id="fields"><label for="reason">Motivo (o jogador vê)</label><input id="reason" maxlength="200" autocomplete="off">
<label for="hours">Duração</label><select id="hours"><option value="1">1 hora</option><option value="24" selected>1 dia</option><option value="168">7 dias</option><option value="720">30 dias</option><option value="0">Permanente</option></select></div>
<p id="wrong" class="error" role="alert"></p><div class="buttons"><button id="yes"></button><button id="no">Cancelar</button></div></dialog>
</main><script nonce="NONCE">${TOOLS}
let all = null, confirmed;
const errors = { login: 'O login não foi concluído. Tente de novo.', discord: 'O Discord não respondeu ao login. Tente de novo em um minuto.', lista: 'Essa conta do Discord não está na lista da staff.' };
const error = errors[new URLSearchParams(location.search).get('erro')];
if (error) $('why').textContent = error;
const lasts = ms => { const m = Math.floor(ms / 60000), h = Math.floor(m / 60); return h ? h + ' h ' + m % 60 + ' min' : m + ' min'; };
const active = s => !s.lifted && (!s.until || s.until > all.now);

function ask(title, what, label, bad, fields, action) {
    $('title').textContent = title; $('what').textContent = what; $('yes').textContent = label;
    $('yes').className = bad ? 'main bad' : 'main'; $('fields').hidden = !fields; $('reason').value = ''; $('wrong').textContent = '';
    confirmed = action; $('ask').showModal();
}
$('no').onclick = () => $('ask').close();
$('reason').onkeydown = e => { if (e.key === 'Enter') $('yes').click(); };
$('yes').onclick = async () => {
    $('yes').disabled = true;
    const wrong = await confirmed();
    $('yes').disabled = false;
    if (wrong) { $('wrong').textContent = wrong; return; }
    $('ask').close(); load();
};
function button(text, name, click) { const b = el('button', text, name); b.onclick = click; return b; }
function row(p) {
    const r = el('div', '', 'row'), i = el('img'); i.src = 'https://mc-heads.net/avatar/' + (p.signed ? p.uuid : p.name) + '/40'; i.alt = ''; i.loading = 'lazy'; i.referrerPolicy = 'no-referrer';
    const t = el('div'), n = el('strong', p.name); n.title = p.uuid; t.append(n);
    if (!p.signed) t.append(el('span', '  conta não verificada', 'soft small'));
    r.append(i, t); return [r, t];
}
function show() {
    if (!all) return;
    const q = $('search').value.trim().toLowerCase(), has = o => !q || [o.name, o.uuid, o.discord, o.discordName].some(v => v && v.toLowerCase().includes(q));
    const players = all.players.filter(has), sanctions = all.sanctions.filter(has);
    $('count').textContent = all.players.length; $('blocked').textContent = all.sanctions.filter(active).length + ' em vigor';
    $('players').replaceChildren(...players.map(p => {
        const li = el('li'), [r, t] = row(p), d = el('div', 'Ativo há ' + lasts(all.now - p.since) + '  ·  ', 'soft small');
        if (p.discord) { const a = el('a', p.discordName ? '@' + p.discordName : 'Discord ' + p.discord); a.href = 'https://discord.com/users/' + p.discord; a.target = '_blank'; a.rel = 'noreferrer'; d.append(a); }
        else d.append('Discord não sincronizado');
        t.append(d);
        const blocked = all.sanctions.some(s => s.uuid === p.uuid && s.signed === p.signed && active(s)), b = button(blocked ? 'Revogado' : 'Revogar', 'bad', () =>
            ask('Revogar ' + p.name + '?', 'Bloqueia todos os módulos desse jogador em até um minuto.', 'Revogar', true, true,
                () => post('/staff/revoke', { uuid: p.uuid, signed: p.signed, reason: $('reason').value, hours: +$('hours').value })));
        b.disabled = blocked; r.append(b); li.append(r); return li;
    }));
    $('sanctions').replaceChildren(...sanctions.map(s => {
        const li = el('li'), [r, t] = row(s), on = active(s);
        t.append(el('div', s.reason), el('div', (s.lifted ? 'Retirada por ' + s.liftedBy + ' em ' + date(s.lifted) : !on ? 'Terminou em ' + date(s.until) : s.until ? 'Até ' + date(s.until) : 'Permanente')
            + '  ·  por ' + s.staff + ' em ' + date(s.at), 'soft small'));
        li.append(r);
        if (s.appeal) li.append(el('div', 'Recurso: ' + s.appeal, 'appeal'));
        if (s.denied) li.append(el('div', 'Recurso negado por ' + s.deniedBy, 'soft small'));
        if (on) {
            const b = el('div', '', 'buttons');
            b.append(button('Retirar bloqueio', '', () => ask('Retirar o bloqueio de ' + s.name + '?', 'Os módulos voltam em até um minuto.', 'Retirar', false, false, () => post('/staff/lift', { id: s.id }))));
            if (s.appeal && !s.denied) b.append(button('Negar recurso', 'bad', () => ask('Negar o recurso de ' + s.name + '?', 'O bloqueio continua e não há outro recurso.', 'Negar', true, false, () => post('/staff/deny', { id: s.id }))));
            li.append(b);
        }
        return li;
    }));
    for (const [list, shown, none] of [['players', players, 'Ninguém com o client aberto.'], ['sanctions', sanctions, 'Nenhuma sanção.']])
        if (!shown.length) $(list).append(el('li', q ? 'Nada com essa busca.' : none, 'soft'));
}
async function load() {
    const r = await fetch('/staff/data').catch(() => null);
    if (r?.status === 401) { all = null; $('login').hidden = false; $('panel').hidden = $('out').hidden = true; $('me').textContent = ''; return; }
    $('trouble').textContent = r?.ok ? '' : 'Sem resposta do servidor. A lista pode estar velha.';
    if (!r?.ok) { $('panel').hidden = false; return; }
    all = await r.json();
    $('me').textContent = '@' + all.me; $('login').hidden = true; $('panel').hidden = $('out').hidden = false;
    show();
}
$('search').oninput = show;
$('out').onclick = async () => { await post('/staff/logout', {}); load(); };
load();
setInterval(() => { if (!document.hidden && $('login').hidden && !$('ask').open) load(); }, 20000);
</script></body></html>`;

export const APPEAL = HEAD('Recurso') + `
<header><h1>Recurso</h1></header><div class="card" id="card"></div>
</main><script nonce="NONCE">${TOOLS}
const s = DATA, c = $('card');
if (!s) c.append(el('p', 'Bloqueio não encontrado. Abra esta página pelo botão do menu do client.'));
else {
    const over = s.lifted || s.until && s.until < Date.now();
    c.append(el('p', over ? s.name + ', esse bloqueio já acabou.' : s.name + ', seus módulos estão bloqueados.'), el('p', 'Motivo: ' + s.reason), el('p', s.until ? 'Até ' + date(s.until) : 'Sem data para acabar', 'soft'));
    if (s.appeal) c.append(el('div', s.appeal, 'appeal'), el('p', over ? '' : s.denied ? 'A staff negou esse recurso.' : 'A staff ainda vai responder. Se aceitar, os módulos voltam sozinhos.', 'soft'));
    else if (!over) {
        const l = el('label', 'Por que o bloqueio deve sair? Você só pode enviar um recurso.'), t = el('textarea'), w = el('p', '', 'error'), b = el('button', 'Enviar recurso', 'main'), d = el('div', '', 'buttons');
        t.id = 'text'; l.htmlFor = 'text'; t.maxLength = 1000; w.setAttribute('role', 'alert');
        b.onclick = async () => { b.disabled = true; const wrong = await post('/appeal', { id: s.id, text: t.value }); if (wrong) { w.textContent = wrong; b.disabled = false; } else location.reload(); };
        d.append(b); c.append(l, t, w, d);
    }
}
</script></body></html>`;

/** Where "Sync Discord" of the client lands. TEXT and BUTTON are filled in by staff.js. */
export const LINK = `<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Los Pitufos</title>
<style nonce="NONCE">body{margin:0;background:#17131f;color:#ece8f4;font:15px system-ui,sans-serif}main{max-width:420px;margin:15vh auto;padding:24px;background:#221c2d;border-radius:10px}
h1{font-size:20px;margin:0 0 12px}a{display:inline-block;background:#c59cff;color:#17131f;padding:10px 16px;border-radius:8px;font-weight:600;text-decoration:none}</style></head>
<body><main><h1>Los Pitufos</h1><p>TEXT</p>BUTTON</main></body></html>`;
