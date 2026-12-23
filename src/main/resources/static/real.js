const realShortcuts = {};
for (const [field, options] of Object.entries({
    origin:['Recebidas','Transitadas','Reabertas'],
    result:['Concluídas','Em aberto','Transferidas'],
    flags:['Bloqueadas','Fora do prazo'],
    events:['Criados','Abertos','Integrados','Fechados','Revistos','Dos quais aprovados']
})) {
    for (const label of options) realShortcuts[label] = {[field]:[label]};
}

function showRealIdentity(d) {
    const date = new Intl.DateTimeFormat('pt-PT',{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit',timeZone:'Europe/Lisbon'});
    const status = (name, source) => '<small>' + name + ' · ' + (source
        ? date.format(new Date(source.synced)) + (source.partial ? ' · dados parciais' : '')
        : 'sem sincronização neste mês') + '</small>';
    identity.innerHTML = `<div class="row"><span class="face">${escapeText(person.value.slice(0,2).toUpperCase())}</span>
        <div><h2>@${escapeText(person.value)}</h2><small>Atividade sincronizada · ${names[month]}</small></div></div>
        <div class="sync-info">${status('Jira',d.jira)}${status('GitLab',d.gitlab)}</div>`;
}

function realChart(period, first, buttons) {
    const counts = period.map(d => [
        d.jira?.items.filter(t => t.result === 'Concluídas').length,
        d.gitlab?.items.filter(m => m.merged).length,
        d.gitlab?.items.filter(m => m.reviewed).length
    ]);
    const colors = ['green','blue','gold'];
    const labels = ['Tarefas concluídas','MR integrados','MR revistos'];
    const maximum = Math.max(1,...counts.flat().filter(Number.isFinite));
    const legend = labels.map((label,j) =>
        `<span><i class="dot" style="background:var(--${colors[j]})"></i>${label}</span>`).join('');
    const lines = counts.map((values,i) => `<div class="chartrow">
        <span class="${first+i===month?'selected':''}">${buttons ? names[first+i] : button('jump',i,names[i],'class="link"')}</span>
        <div>${values.map((n,j) => bar((n || 0)*100/maximum,colors[j])).join('')}</div>
        <div>${values.map((n,j) => `<small style="display:block;color:var(--${colors[j]})">${n ?? '—'} ${(n===1 ? ['tarefa','integrado','revisto'] : ['tarefas','integrados','revistos'])[j]}</small>`).join('')}</div>
        </div>`).join('');
    return `${buttons ? '' : '<h3>Atividade anual</h3>'}<div class="pane"><div class="row mut">${legend}</div>
        ${lines}<small class="source-note">Escala comum até ${maximum} · — sem dados sincronizados</small>${buttons}</div>`;
}

function realRows(d) {
    return d.gitlab.items.map(m => ({...m,
        events:[m.created && 'Criados',m.open && 'Abertos',m.merged && 'Integrados',m.closed && 'Fechados',
            m.reviewed && 'Revistos',m.approved && 'Dos quais aprovados'].filter(Boolean)
    }));
}

function realMrItem(m) {
    return `<article class="item"><div class="row"><b>${escapeText(m.id)} · ${escapeText(m.application)}</b>
        <span>${m.reviewed?'Colaboração':'Próprio'}</span></div>
        <small>${escapeText(m.activity)} · Pipeline ${escapeText(m.pipeline)}</small>
        <small>${escapeText(m.keys.join(' · ') || 'Sem referência Jira')}</small></article>`;
}

function realGitLab(d) {
    if (!d.gitlab) return missing('GitLab');
    const rows = realRows(d);
    const totals = options => Object.fromEntries(options.map(label => [label, rows.filter(r => r.events.includes(label)).length]));
    const own = totals(['Criados','Abertos','Integrados','Fechados']);
    const reviews = totals(['Revistos','Dos quais aprovados']);
    if (tab === 0) return panel('Merge requests', Object.entries({...own,...reviews})
        .map(([k,v]) => row(k,v)).join('') + link(2,'Ver atividade no GitLab'));
    return panel('Merge requests', '<div class="mr-summary"><b>Próprios</b>' + stats(own) +
        '<b>Colaboração</b>' + stats(reviews) + '</div><small>Abertos à data de corte. Um MR pode ser criado e integrado no mesmo mês.</small>') +
        explorer(rows,{events:'Atividade',application:'Repositório',pipeline:'Pipeline'},realMrItem,'merge requests');
}

function realTaskItem(t) {
    return `<article class="item task-entry"><div class="row"><b>${escapeText(t.id)} · ${escapeText(t.category)}</b>
        <span>${escapeText(t.state)}</span></div>
        <small>${escapeText([t.origin,t.result,t.priority,...t.labels].join(' · '))}</small>
        <small>${escapeText(t.sprint.join(' · '))}${t.due ? ' · Prazo ' + escapeText(t.due) : ''}</small>
        ${t.flags.length ? '<small class="flag">'+t.flags.join(' · ')+'</small>':''}</article>`;
}

function realJira(d) {
    if (!d.jira) return missing('Jira');
    const rows = d.jira.items.map(t => ({...t, project:t.id.split('-')[0],
        labels:t.labels?.length ? t.labels : ['Sem etiquetas'], sprint:t.sprint.length ? t.sprint : ['Sem sprint'],
        flags:[t.blocked && 'Bloqueadas',t.overdue && 'Fora do prazo'].filter(Boolean)}));
    const counts = {};
    for (const [label,filter] of Object.entries(realShortcuts)) {
        const [field] = Object.keys(filter);
        if (field === 'events') continue;
        counts[label] = rows.filter(t => valuesFor(t,field).includes(label)).length;
    }
    if (!counts.Reabertas) delete counts.Reabertas;
    if (!counts.Transferidas) delete counts.Transferidas;
    if (!rows.some(t => t.due)) delete counts['Fora do prazo'];
    const totals = stats(counts).replace('class="stats"', 'class="stats real-stats"');
    if (!tab) return panel('Tarefas', totals + link(1,'Consultar tarefas'));
    const list = explorer(rows,{origin:'Origem',result:'Resultado',state:'Estado',flags:'Atenção',
        category:'Tipo Jira',project:'Projeto',priority:'Prioridade',labels:'Etiquetas',sprint:'Sprint'},realTaskItem,'tarefas');
    return panel('Tarefas',totals + `<section class="jira-states"><h3>Estados do Jira</h3>
        <div class="state-options real-states">${cardsFor('state')}</div>
        <small>Último estado durante a atribuição no mês. Inclui tarefas transferidas.</small></section>`) + list;
}

function realOrigins(d) {
    const items = d.jira.items;
    const columns = ['Concluídas','Em aberto','Transferidas'].filter(c => c !== 'Transferidas' || items.some(t=>t.result===c));
    const line = (label,rows) => `<tr><th>${label}</th>${columns.map(c=>'<td>'+rows.filter(t=>t.result===c).length+'</td>').join('')}<td>${rows.length}</td></tr>`;
    return panel('Tarefas por origem',`<table class="origins real-table"><thead><tr><th>Origem</th>
        ${columns.map(c=>'<th>'+c+'</th>').join('')}<th>Total</th></tr></thead>
        <tbody>${['Transitadas','Recebidas','Reabertas'].filter(c=>c!=='Reabertas'||items.some(t=>t.origin===c))
        .map(c=>line(c,items.filter(t=>t.origin===c))).join('')}</tbody><tfoot>${line('Total',items)}</tfoot></table>`);
}

function missing(service) {
    return panel(service==='Jira'?'Tarefas':'Merge requests',
        `<p>Sem dados do ${service} para ${names[month].toLowerCase()}.</p><small>Sincroniza este período para consultar a atividade.</small>`);
}

function realContent(d) {
    if (tab === 1) return realJira(d);
    if (tab === 2) return realGitLab(d);
    if (tab === 3) return realChart(year,0,'');
    const open = d.jira?.items.filter(t=>t.result==='Em aberto') || [];
    const attention = d.jira ? panel('Pontos de atenção',
        row('Em aberto',open.length) + row('Bloqueadas',open.filter(t=>t.blocked).length) +
        row('Fora do prazo',open.some(t=>t.due)?open.filter(t=>t.overdue).length:'Sem prazos registados') +
        '<small class="source-note">Capacidade mensal indisponível.</small>') : '';
    return realJira(d) + (d.jira ? '<div class="pair">' + attention + realGitLab(d) + '</div>' + realOrigins(d) : realGitLab(d));
}
