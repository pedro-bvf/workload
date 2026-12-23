const view = document.querySelector('#view');
const nav = document.querySelector('nav');
const tabs = ['Visão geral', 'Tarefas', 'GitLab', 'Evolução', 'Perfil e formação', 'Feedback privado'];
const names = 'Janeiro Fevereiro Março Abril Maio Junho Julho Agosto Setembro Outubro Novembro Dezembro'.split(' ');
const loadSignalLabels = new Map([
    ['INSUFFICIENT_DATA', 'Dados insuficientes'],
    ['NO_TASKS', 'Sem tarefas registadas'],
    ['ABOVE_CAPACITY', 'Carga acima da capacidade'],
    ['LOW_ACTIVITY', 'Pouca atividade atribuída'],
    ['WITHIN_CAPACITY', 'Carga dentro da capacidade']
]);
let year, month, tab = 0;

const escapeText = text => String(text).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');
const panel = (title, body) => `<section class="pane"><h3>${title}</h3>${body}</section>`;
const collapsed = new Set([
    '1-Filtros',
    '1-Lista de tarefas',
    '2-Filtros',
    '2-Lista de merge requests',
    '4-Outros registos',
    '4-Perfil profissional'
]);

function collapsible(title, body) {
    const key = tab + '-' + title;
    return `<details class="pane" data-panel="${key}" ${collapsed.has(key) ? '' : 'open'}>
        <summary><h3>${title}</h3></summary>${body}</details>`;
}

view.addEventListener('toggle', event => {
    const key = event.target.dataset.panel;
    if (!key) return;
    if (event.target.open) collapsed.delete(key);
    else collapsed.add(key);
}, true);

const row = (label, value) => `<div class="row item"><span>${label}</span><b>${value}</b></div>`;
const button = (key, value, text, attrs = '') => `<button data-${key}="${value}" ${attrs}>${text}</button>`;
const link = (index, label) => button('tab', index, label + ' →', 'class="link"');
const bar = (percent, color = 'blue') =>
    `<div class="track"><i style="width:${percent}%;background:var(--${color})"></i></div>`;
const demoShortcuts = {
    Recebidas: {origin: ['Recebidas no mês']},
    Transitadas: {origin: ['Transitadas']},
    Concluídas: {state: ['Resolvidas', 'Fechadas']},
    'Em aberto': {state: ['Por fazer', 'Em progresso', 'Em testes', 'Em espera']},
    Bloqueadas: {state: ['Em espera']},
    'Fora do prazo': {deadline: ['Em aberto fora do prazo']},
    Criados: {participation: ['Próprios']},
    Abertos: {participation: ['Próprios'], mrState: ['Aberto']},
    Integrados: {participation: ['Próprios'], mrState: ['Integrado']},
    Fechados: {participation: ['Próprios'], mrState: ['Fechado']},
    Revistos: {participation: ['Colaboração'], review: ['Revistos']},
    'Dos quais aprovados': {participation: ['Colaboração'], review: ['Aprovados']}
};

let shortcuts = demoShortcuts;

function shortcut(label, body) {
    return button('shortcut', label, body, `class="metric" aria-controls="list-results" title="Ver lista · ${label}"`);
}

function stats(values) {
    return '<div class="stats">' + Object.entries(values).map(([label, count]) => {
        const body = `<small>${label}</small><strong>${count}</strong>`;
        return tab === 1 || tab === 2 ? shortcut(label, body) : `<div>${body}</div>`;
    }).join('') + '</div>';
}

const empty = '<p>Sem registos no período.</p>';

function navigation() {
    const start = Math.floor(month / 3) * 3;
    const quarter = year.slice(start, start + 3);
    const picker = `<div class="row">
        ${button('month', month - 3, '‹ Anterior', start === 0 ? 'disabled' : '')}
        <b>${start / 3 + 1}º trimestre · ${year[0].month.slice(0,4)}</b>
        ${button('month', month + 3, 'Seguinte ›', start === 9 ? 'disabled' : '')}</div>`;
    const buttons = '<div class="months">' + quarter.map((_, i) =>
        button('month', start + i, names[start + i], `aria-pressed="${start+i === month}"`)).join('') + '</div>';
    if (tab !== 0) return picker + buttons;
    if (realMode) return picker + realChart(quarter, start, buttons);
    const ratio = d => d.capacityHours && !d.hasUnknownEffort ? d.assignedHours / d.capacityHours : null;
    const scale = Math.max(1.25, ...quarter.map(ratio));
    const chart = quarter.map((d, i) => {
        const n = d.tasks.length;
        const load = ratio(d);
        return `<div class="chartrow"><span class="${start+i === month ? 'selected' : ''}">${names[start+i]}</span>
            <div>${bar(load * 100 / scale, 'blue')}
            ${bar(n ? d.completedTasks / n * 100 / scale : 0, 'green')}</div>
            <small>${load === null ? '—' : d.assignedHours} / ${d.capacityHours ?? '—'} h<br>
            ${d.completedTasks} / ${n} tarefas</small></div>`;
    }).join('');
    return picker + `<div class="pane">
        <div class="row mut"><span><i class="dot" style="background:var(--blue)"></i>Carga atribuída / capacidade</span>
        <span><i class="dot" style="background:var(--green)"></i>Tarefas concluídas / atribuídas</span></div>
        ${chart}<small>Escala comum até ${Math.round(scale*100)}% · Conclusões das tarefas atribuídas no mês</small>${buttons}</div>`;
}

const taskStates = new Map([
    ['Por fazer', 'var(--sub)'],
    ['Em progresso', 'var(--blue)'],
    ['Em testes', '#c4a4ff'],
    ['Em espera', 'var(--gold)'],
    ['Resolvidas', 'var(--green)'],
    ['Fechadas', '#99d98c']
]);

function stateAt(task, end) {
    if (task.completedDate && task.completedDate <= end) {
        return task.closedDate && task.closedDate <= end ? 'Fechadas' : 'Resolvidas';
    }
    if (task.blocker) return 'Em espera';
    if (task.testingDate && task.testingDate <= end) return 'Em testes';
    if (task.startedDate && task.startedDate <= end) return 'Em progresso';
    return 'Por fazer';
}

function mrState(entry, end) {
    if (entry.mergedDate && entry.mergedDate <= end) return 'Integrado';
    if (entry.mr?.closed && entry.mr.closed <= end) return 'Fechado';
    return 'Aberto';
}

function mrStatus(entry, end) {
    const state = mrState(entry, end);
    const date = state === 'Integrado' ? entry.mergedDate : entry.mr?.closed;
    return state === 'Aberto' ? state : state + ' em ' + date;
}

function collaboration(d) {
    const grouped = new Map();
    for (const event of d.reviews) {
        if (event.date > d.end) continue;
        if (!grouped.has(event.id)) grouped.set(event.id, {...event, dates:[], approvalsGiven:[]});
        const entry = grouped.get(event.id);
        entry.dates.push(event.date);
        if (event.mr?.approved) entry.approvalsGiven.push(event.date);
    }
    return [...grouped.values()];
}

function mrItem({entry, participation}) {
    const end = year[month].end;
    const info = entry.mr || {};
    const ticket = entry.dates ? info.jiraKey : entry.id;
    const dates = entry.dates ? row('Revisões', escapeText(entry.dates.sort().join(' · '))) : '';
    const approvals = entry.approvalsGiven?.length
        ? row('Aprovação dada', escapeText(entry.approvalsGiven.sort().join(' · '))) : '';
    return `<details class="item">
        <summary><b>${participation}</b> · ${escapeText(entry.mergeRequest || entry.id)} · ${escapeText(entry.title)}
            <small>${escapeText(entry.application || '—')} · ${escapeText(ticket || 'Sem tarefa associada')} · ${escapeText(mrStatus(entry, end))}</small>
        </summary>
        ${entry.dates ? '' : row('Atribuição', escapeText(entry.date))}
        ${row('Criação', escapeText(info.created || '—'))}
        ${row('Pipeline', escapeText(info.pipeline || '—'))}
        ${row('Aprovações recebidas', info.approvals ?? '—')}
        ${dates}${approvals}
    </details>`;
}

function mergeRequestPanel(d, created, integrated) {
    const heading = 'Merge requests';
    const reviewed = collaboration(d);
    const open = created.filter(e => mrState(e, d.end) === 'Aberto');
    const closed = created.filter(e => mrState(e, d.end) === 'Fechado');
    const approved = reviewed.filter(e => e.approvalsGiven.length);
    if (tab === 0) {
        return panel(heading,
            row('Criados', created.length) + row('Abertos', open.length) +
            row('Integrados', integrated.length) + row('Fechados', closed.length) +
            row('Revistos', reviewed.length) + row('Aprovados', approved.length) +
            link(2, 'Ver atividade no GitLab'));
    }
    const rows = [...created, ...reviewed].map(entry => ({
        entry,
        participation: entry.dates ? 'Colaboração' : 'Próprios',
        mrState: mrState(entry, d.end),
        review: entry.dates ? ['Revistos', ...(entry.approvalsGiven.length ? ['Aprovados'] : [])] : [],
        application: entry.application || 'Sem aplicação',
        pipeline: entry.mr?.pipeline || 'Sem informação'
    }));
    const summary = panel(heading,
        '<div class="mr-summary"><b>Próprios</b>' +
        stats({Criados: created.length, Abertos: open.length, Integrados: integrated.length, Fechados: closed.length}) +
        '<b>Colaboração</b>' + stats({Revistos: reviewed.length, 'Dos quais aprovados': approved.length}) + '</div>');
    return summary + explorer(rows, mrFilters, mrItem, 'merge requests');
}

const mrFilters = {
    participation: 'Participação', mrState: 'Estado', review: 'Colaboração',
    application: 'Aplicação', pipeline: 'Pipeline'
};
const mrSummaryFields = ['participation', 'mrState', 'review'];

const priorityColors = new Map([
    ['Alta', '#ff9090'], ['Media', 'var(--gold)'], ['Baja', 'var(--blue)']
]);

const taskFilters = {
    origin: 'Origem', state: 'Estado', category: 'Tipo Jira',
    application: 'Aplicação', priority: 'Prioridade', labels: 'Etiquetas', deadline: 'Prazo'
};
const taskSummaryFields = ['origin', 'state', 'deadline'];
const selections = {1: new Map(), 2: new Map()};
let activeList;

function overdueAt(task, end) {
    return task.dueDate && task.dueDate <= end && (!task.completedDate || task.completedDate > end);
}

function taskRow(task, d) {
    const labels = new Set((task.labels || []).map(label => label.trim()).filter(Boolean));
    return {
        task,
        origin: task.date.startsWith(d.month) ? 'Recebidas no mês' : 'Transitadas',
        state: stateAt(task, d.end),
        deadline: overdueAt(task, d.end) ? ['Em aberto fora do prazo'] : [],
        category: task.category || 'Sem tipo',
        application: task.application || 'Sem aplicação',
        priority: task.priority || 'Sem prioridade',
        labels: labels.size ? [...labels] : ['Sem etiquetas']
    };
}

function valuesFor(entry, field) {
    return Array.isArray(entry[field]) ? entry[field] : [entry[field]];
}

function matchesFilters(entry, except) {
    for (const [field, values] of selections[tab]) {
        if (field !== except && !valuesFor(entry, field).some(value => values.has(value))) return false;
    }
    return true;
}

function filterOptions(field) {
    if (!realMode && field === 'state') return [...taskStates.keys()];
    const labels = new Set(activeList.rows.flatMap(entry => valuesFor(entry, field)));
    if (field === 'priority') return [...new Set([...priorityColors.keys(), ...labels])].filter(x => labels.has(x));
    return [...labels].sort((a,b) => a.localeCompare(b, 'pt'));
}

function cardsFor(field) {
    return filterOptions(field).map(label => {
        const color = taskStates.get(label) || priorityColors.get(label) || 'var(--blue)';
        return `<button class="state-filter" data-field="${field}" value="${escapeText(label).replaceAll('"','&quot;')}"
            style="--state:${color}" aria-pressed="false" aria-controls="list-results">
            <span>${escapeText(label)}</span><b></b></button>`;
    }).join('');
}

function filterCards() {
    const summaryFields = realMode ? ['origin','result','state','flags','events'] : tab === 1 ? taskSummaryFields : mrSummaryFields;
    const groups = Object.entries(activeList.facets)
        .filter(([field]) => !summaryFields.includes(field))
        .map(([field, title]) =>
            `<fieldset><legend>${title}</legend><div class="state-options distribution">${cardsFor(field)}</div></fieldset>`);
    return `<div class="task-filters">${groups.join('')}</div>`;
}

function taskItem(entry) {
    const e = entry.task;
    const end = year[month].end;
    const done = e.completedDate && e.completedDate <= end;
    const mr = e.mergeRequest && (!e.mr?.created || e.mr.created <= end)
        ? `<small>GitLab · ${escapeText(e.mergeRequest)} · ${escapeText(mrStatus(e, end))}</small>` : '';
    const state = {Resolvidas:'Resolvida', Fechadas:'Fechada'}[entry.state] || entry.state;
    return `<article class="item task-entry">
        <div class="row"><b>${escapeText(e.id)} · ${escapeText(e.title)}</b><span>${escapeText(state)}</span></div>
        <small>${escapeText(entry.category)} · ${escapeText(entry.application)} · ${escapeText(entry.priority)} · ${escapeText(entry.labels.join(', '))}</small>
        <small>Atribuição ${e.date} · ${e.effortHours ?? '—'} h estimadas · Prazo ${e.dueDate ?? 'por definir'}
        ${done ? ' · Conclusão ' + e.completedDate : ''}</small>
        ${!done && e.blocker ? '<small class="flag">' + escapeText(e.blocker) + '</small>' : ''}${mr}</article>`;
}

function updateResults() {
    const selectedFilters = selections[tab];
    const {facets, item, noun} = activeList;
    const mrSelectionSize = mrSummaryFields.filter(field => selectedFilters.has(field)).length;
    for (const control of view.querySelectorAll('[data-shortcut]')) {
        const preset = Object.entries(shortcuts[control.dataset.shortcut]);
        const active = (realMode || tab === 1 || preset.length === mrSelectionSize) && preset.every(([field, values]) => {
            const selected = selectedFilters.get(field);
            return selected?.size === values.length && values.every(value => selected.has(value));
        });
        control.setAttribute('aria-pressed', String(active));
    }
    for (const card of view.querySelectorAll('[data-field]')) {
        const field = card.dataset.field;
        const selected = selectedFilters.get(field)?.has(card.value) || false;
        const count = activeList.rows.filter(e => matchesFilters(e, field) && valuesFor(e, field).includes(card.value)).length;
        card.setAttribute('aria-pressed', String(selected));
        card.querySelector('b').textContent = count;
    }
    const results = activeList.rows.filter(entry => matchesFilters(entry));
    const filters = [...selectedFilters].map(([key, values]) => facets[key] + ': ' + [...values].join(' ou '));
    view.querySelector('#active-filters').textContent = filters.join(' · ');
    view.querySelector('#clear-filters').hidden = !filters.length;
    view.querySelector('#list-count').textContent = results.length + ' de ' + activeList.rows.length + ' ' + noun;
    view.querySelector('#list-results').innerHTML = results.map(item).join('') ||
        `<p>Sem ${noun} para os filtros selecionados.</p>`;
}

function changeFilter(control) {
    const selectedFilters = selections[tab];
    const preset = control.dataset?.shortcut;
    const deselect = preset && control.getAttribute('aria-pressed') === 'true';
    if (control.id === 'clear-filters') {
        selectedFilters.clear();
    } else if (preset) {
        const fields = realMode || tab === 1 ? Object.keys(shortcuts[preset]) : mrSummaryFields;
        fields.forEach(field => selectedFilters.delete(field));
        if (!deselect) {
            for (const [field, values] of Object.entries(shortcuts[preset])) {
                selectedFilters.set(field, new Set(values));
            }
        }
    } else {
        const key = control.dataset.field;
        const values = selectedFilters.get(key) || new Set();
        if (values.has(control.value)) values.delete(control.value);
        else values.add(control.value);
        if (values.size) selectedFilters.set(key, values);
        else selectedFilters.delete(key);
    }
    updateResults();
    const list = view.querySelector('#list-results').closest('details');
    list.open = true;
    if ((preset && !deselect) || control.dataset?.field === 'state') {
        list.querySelector('summary').scrollIntoView({block:'nearest'});
    }
}

function taskExplorer(d) {
    const rows = [...d.open, ...d.closed].map(e => taskRow(e, d))
        .sort((a,b) => b.task.date.localeCompare(a.task.date));
    return explorer(rows, taskFilters, taskItem, 'tarefas');
}

function explorer(rows, facets, item, noun) {
    activeList = {rows, facets, item, noun};
    return collapsible('Filtros', filterCards()) +
        `<div class="row task-toolbar"><strong id="list-count" role="status"></strong>
        <button id="clear-filters" class="link" hidden>Limpar filtros</button></div>
        <small id="active-filters"></small>` +
        collapsible('Lista de ' + noun, '<div class="state-list" id="list-results"></div>');
}

function annual() {
    const max = Math.max(1, ...year.map(d => d.open.length));
    const chart = year.map((d, i) => `<div class="annual">
        ${button('jump', i, names[i], 'class="link"')}${bar(100*d.open.length/max, i === month ? 'green' : 'blue')}
        <b>${d.open.length}</b></div>`).join('');
    const sum = fn => year.reduce((total, d) => total + fn(d), 0);
    return panel('Tarefas em aberto no fim de cada mês · 2026', chart) +
        panel('Acumulado de 2026', stats({Recebidas:sum(d => d.tasks.length), Concluídas:sum(d => d.closed.length),
            'Em aberto':year.at(-1).open.length, 'Formação registada':sum(d => d.knownTrainingHours) + ' h'}) +
            (year.some(d => d.hasUnknownTrainingHours) ? '<small>Há formações sem duração registada.</small>' : ''));
}

function feedback() {
    const questions = ['Como sentiste a carga de trabalho?', 'O trabalho foi desafiante?',
        'Tiveste tempo para aprender?', 'Tiveste o apoio necessário?'];
    return panel('O meu mês · ' + names[month], '<small>Simulação voluntária. As respostas ficam apenas neste ecrã e desaparecem ao mudar de vista.</small>' +
        questions.map((text, i) => {
            const options = i ? ['Nada','Pouco','O suficiente','Muito'] : ['Muito baixa','Baixa','Adequada','Alta','Muito alta'];
            return `<label>${text}<select><option>Sem resposta</option>${options.map(x => '<option>'+x+'</option>').join('')}</select></label>`;
        }).join('') + '<label>O que gostarias de discutir na próxima reunião?<textarea rows="3"></textarea></label>');
}

const courseDate = new Intl.DateTimeFormat('pt-PT', { day: 'numeric', month: 'short', timeZone: 'UTC' });

function completedCourses(entries) {
    return [...entries].sort((a,b) => b.date.localeCompare(a.date)).map(e =>
        `<div class="course">
            <code>${escapeText(e.id)}</code>
            <b>${escapeText(e.title)}</b>
            <time datetime="${e.date}">✓ ${courseDate.format(new Date(e.date))}</time>
        </div>`).join('') || '<p>Sem formações concluídas neste mês.</p>';
}

// Exemplos sem data de conclusão, independentes do mês selecionado.
const enrolments = [
    ['CRE071', 'Testear y Operar API', 'Currículo', 'Em curso'],
    ['CRE088', 'Spring Boot CNA Básico', 'Currículo', 'Em curso'],
    ['DD261110', 'Diagnóstico Back', 'Sessão', 'Registado']
];

function enrolmentRow([code, title, type, status]) {
    return `<div class="enrolment">
        <div>${escapeText(title)}<small>${escapeText(code)} · ${escapeText(type)}</small></div>
        <span class="${status === 'Em curso' ? 'active-course' : ''}">${escapeText(status)}</span>
    </div>`;
}

function profile(d) {
    const heading = 'Concluídas em ' + names[month].toLowerCase() + ' · ' + d.training.length;
    return panel(heading, completedCourses(d.training)) +
        collapsible('Em curso e inscrições', '<p class="mut">Estado atual · Sem data de conclusão</p>' +
            enrolments.map(enrolmentRow).join('')) +
        collapsible('Outros registos', enrolmentRow(['CRE373', 'Kubernetes Práctico', 'Sessão', 'Não comparência'])) +
        collapsible('Perfil profissional', row('Equipa · responsável','Stock · A. Silva') +
            row('Responsabilidade','API de inventário') + row('Competências','Java · Spring · SQL') +
            row('Interesses','Observabilidade · Kafka') +
            row('Capacidade em ' + names[month].toLowerCase(), d.capacityHours + ' h') +
            row('Objetivo','Preparar uma sessão de mentoria') +
            row('Partilha de conhecimento','Formar um segundo responsável pela API'));
}

function tasksByOrigin(d) {
    const fromPreviousMonths = task => task.date.slice(0, 7) < d.month;
    const carriedDone = d.closed.filter(fromPreviousMonths).length;
    const carriedOpen = d.open.filter(fromPreviousMonths).length;
    const previous = month === 0 ? 'Meses anteriores' : 'Transitadas de ' + names[month - 1].toLowerCase();
    const current = 'Recebidas em ' + names[month].toLowerCase();
    const line = (label, done, open) => `<tr>
        <th scope="row">${label}</th><td>${done}</td><td>${open}</td><td>${done + open}</td>
    </tr>`;
    return panel('Tarefas por origem', `
        <table class="origins" aria-label="Tarefas por origem em ${names[month].toLowerCase()}">
            <thead><tr><th scope="col">Origem</th><th scope="col">Concluídas</th>
                <th scope="col">Em aberto</th><th scope="col">Total</th></tr></thead>
            <tbody>
                ${line(previous, carriedDone, carriedOpen)}
                ${line(current, d.closed.length - carriedDone, d.open.length - carriedOpen)}
            </tbody>
            <tfoot>${line('Total', d.closed.length, d.open.length)}</tfoot>
        </table>`);
}

function content(d) {
    if (tab === 3) return annual();
    if (tab === 5) return feedback();
    if (tab === 4) return profile(d);

    const carried = year[month-1]?.open || [];
    const blocked = d.open.filter(e => e.blocker);
    const overdue = d.open.filter(e => overdueAt(e, d.end));
    const totals = `<div class="task-totals">${stats({
        Transitadas: carried.length, Recebidas: d.tasks.length, Concluídas: d.closed.length,
        'Em aberto': d.open.length, Bloqueadas: blocked.length, 'Fora do prazo': overdue.length
    })}</div>`;
    const linked = d.tasks.filter(e => e.mergeRequest && (!e.mr?.created || e.mr.created <= d.end));
    const integrated = linked.filter(e => mrState(e, d.end) === 'Integrado');
    if (tab === 2) return mergeRequestPanel(d, linked, integrated);
    const excess = d.assignedHours - d.capacityHours;
    const reasons = [...new Set(blocked.map(e => e.blocker))].map(escapeText);
    const attention =
        (blocked.length ? `<div class="item"><b class="flag">${blocked.length === 1 ? '1 tarefa bloqueada' : blocked.length + ' tarefas bloqueadas'}</b>
            <br><small>${reasons.join(' · ')}</small></div>` : '') +
        (excess > 0 && !d.hasUnknownEffort && d.capacityHours > 0
            ? `<div class="item"><b>${excess} h acima da capacidade</b><br><small>Rever prioridades e disponibilidade</small></div>`
            : row('Carga atribuída',loadSignalLabels.get(d.loadSignal) ?? 'Carga indisponível')) +
        (tab === 0 ? link(1,'Consultar tarefas') : '');
    if (tab === 1) {
        const states = `<section class="jira-states" aria-labelledby="jira-title">
            <h3 id="jira-title">Estados do Jira</h3>
            <div class="state-options">${cardsFor('state')}</div>
            <small>Concluídas = Resolvidas + Fechadas</small>
        </section>`;
        const notes = '<section class="attention"><h3>Pontos de atenção</h3>' + attention + '</section>';
        return panel('Tarefas', totals + states + notes) + taskExplorer(d);
    }
    const summary = panel('Tarefas', totals);
    const courses = panel('Formação concluída', completedCourses(d.training));
    return summary + '<div class="pair">' + panel('Pontos de atenção', attention) + mergeRequestPanel(d, linked, integrated) +
        '</div>' + tasksByOrigin(d) + courses;
}

function render() {
    activeList = null;
    shortcuts = realMode ? realShortcuts : demoShortcuts;
    const available = realMode ? tabs.slice(0,4) : tabs;
    nav.innerHTML = available.map((label,i) => button('tab',i,label,`aria-pressed="${tab===i}"`)).join('');
    const current = year[month];
    if (realMode) showRealIdentity(current);
    view.innerHTML = (tab === 3 ? '' : navigation()) + (realMode ? realContent(current) : content(current));
    if (activeList) updateResults();
}

const identity = document.querySelector('#identity');
const demoIdentity = identity.innerHTML;
const person = document.querySelector('#person');
const yearPicker = document.querySelector('#real-year');
const calendar = document.querySelector('#calendar');
let realMode = false, requestId = 0, loaded = '', demoYear;
const params = () => new URLSearchParams(location.search);
function move(changes) {
    const next = params();
    for (const [k,v] of Object.entries(changes)) v == null ? next.delete(k) : next.set(k,v);
    history.pushState(null,'','?' + next);
    selectLocation();
}

async function readJson(path) {
    const response = await fetch(path, {cache:'no-store'});
    if (!response.ok) throw Error();
    return response.json();
}

async function selectLocation() {
    const id = ++requestId;
    const query = params();
    const real = query.get('dados') === 'reais';
    const target = real ? 'real/' + (query.get('user') || '') + '/' + (query.get('ano') || '') : 'demo';
    const switching = loaded !== target;
    document.querySelector('#demo').setAttribute('aria-pressed',String(!real));
    document.querySelector('#real').setAttribute('aria-pressed',String(real));
    person.hidden = !real;
    if (switching) {
        loaded = '';
        nav.innerHTML = identity.innerHTML = '';
        view.textContent = 'A carregar atividade…';
        calendar.textContent = '';
        person.hidden = yearPicker.hidden = true;
        try {
            if (real) {
                const users = await readJson('/api/atividade/real');
                if (id !== requestId) return;
                if (!users.length) {
                    view.innerHTML = panel('Sem dados sincronizados', '<p>Executa ./sync.zsh jira ou ./sync.zsh gitlab e volta a selecionar Dados reais.</p>');
                    return;
                }
                const user = query.get('user') || users[0];
                person.replaceChildren(...users.map(u => new Option('@'+u,u)));
                person.hidden = false;
                person.value = user;
                if (!users.includes(user)) throw Error();
                const data = await readJson('/api/atividade/real?user='+encodeURIComponent(user));
                if (id !== requestId) return;
                const latest = Object.keys(data).sort().at(-1);
                const years = [...new Set(Object.keys(data).map(key=>key.slice(0,4)))].sort();
                const requested = query.get('ano') || query.get('mes')?.slice(0,4);
                const selectedYear = years.includes(requested) ? requested : latest.slice(0,4);
                yearPicker.replaceChildren(...years.map(y => new Option(y,y)));
                yearPicker.value = selectedYear;
                yearPicker.hidden = years.length === 1;
                year = names.map((_,i) => {
                    const key = selectedYear + '-' + String(i+1).padStart(2,'0');
                    return {month:key,...data[key]};
                });
            } else {
                if (!demoYear) {
                    const {monthly} = await readJson('/api/atividade');
                    const tasks = monthly.flatMap(d => d.tasks);
                    demoYear = monthly.map(d => ({...d, end:d.cutoff,
                        open:tasks.filter(e => e.date <= d.cutoff && (!e.completedDate || e.completedDate > d.cutoff)),
                        closed:tasks.filter(e => e.completedDate?.startsWith(d.month) && e.completedDate <= d.cutoff)}));
                }
                if (id !== requestId) return;
                year = demoYear;
                identity.innerHTML = demoIdentity;
            }
        } catch {
            if (id === requestId) view.textContent = 'Não foi possível carregar a atividade. Seleciona novamente a fonte ou outro colaborador.';
            return;
        }
        loaded = target;
        realMode = real;
        calendar.textContent = yearPicker.hidden ? year[0].month.slice(0,4) : '';
    }
    const index = year.findIndex(d => d.month === query.get('mes'));
    const nextMonth = index >= 0 ? index : real ? year.findLastIndex(d => d.jira || d.gitlab) : 11;
    if (switching || nextMonth !== month) Object.values(selections).forEach(filters => filters.clear());
    month = nextMonth;
    tab = tabs.findIndex((_,i) => String(i) === query.get('area'));
    if (tab < 0 || real && tab > 3) tab = 0;
    render();
}

document.querySelector('#demo').onclick = () => move({dados:null,user:null,ano:null,mes:year?.[month]?.month.replace(/^\d{4}/,'2026')});
document.querySelector('#real').onclick = () => {
    loaded = '';
    move({dados:'reais',user:params().get('user')});
};
yearPicker.onchange = () => move({ano:yearPicker.value,mes:null});
person.onchange = () => move({user:person.value});
window.addEventListener('popstate',selectLocation);
document.querySelector('main').addEventListener('click', event => {
    const control = event.target.closest('button');
    if (!control || control.disabled) return;
    if (control.matches('[data-shortcut], [data-field], #clear-filters')) return changeFilter(control);
    const data = control.dataset;
    const next = Number(data.month ?? data.jump ?? month);
    const area = data.jump !== undefined ? 0 : Number(data.tab ?? tab);
    if (next === month && area === tab) return;
    const step = next - month;
    const fromNav = nav.contains(control);
    move({mes:year[next].month,area});
    const focus = document.querySelector(data.tab !== undefined ? 'nav [aria-pressed=true]' : '.months [aria-pressed=true]');
    const arrow = Math.abs(step) === 3 && data.month !== undefined
        ? view.querySelector(`button[data-month="${next + step}"]:enabled`) : null;
    (arrow || focus)?.focus({preventScroll:true});
    if (!fromNav && (data.tab !== undefined || data.jump !== undefined)) window.scrollTo(0, 0);
});
selectLocation();
