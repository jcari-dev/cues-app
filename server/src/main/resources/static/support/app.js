'use strict';

(function () {
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  const els = Object.fromEntries([
    'lookup', 'account', 'from', 'to', 'submit', 'zone', 'error', 'empty', 'result', 'crumb-account', 'title-account',
    'range', 'chain-pill', 'verdict', 'verdict-icon', 'verdict-title', 'verdict-detail', 'facts', 'search', 'problems',
    'all', 'count', 'timeline', 'chain', 'chain-checked', 'ticket', 'copy', 'record', 'toast', 'attention', 'alert-list',
    'no-alerts', 'recent', 'recent-list', 'hold', 'hold-text'
  ].map((id) => [id, document.getElementById(id)]));

  const state = { account: '', from: '', to: '', q: '', problems: false, all: false, trail: null };
  const ICONS = { ok: '✓', fail: '!', unclear: '?' };
  const SOURCES = { browser: ['Browser', 'tag'], server: ['Server', 'tag tag-server'], system: ['Cues', 'tag'] };
  const dayFormat = new Intl.DateTimeFormat(undefined, { weekday: 'long', month: 'long', day: 'numeric', year: 'numeric' });
  const shortDay = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
  const timeFormat = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', second: '2-digit' });
  const whenFormat = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });

  function el(tag, attrs, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(attrs || {})) {
      if (value === undefined || value === null || value === false) continue;
      if (key === 'class') node.className = value;
      else if (key.startsWith('data-') || key.startsWith('aria-')) node.setAttribute(key, value);
      else node[key] = value;
    }
    for (const child of children.flat()) {
      if (child !== undefined && child !== null && child !== false) node.append(child);
    }
    return node;
  }

  /** Splits text around search matches so they can be marked, without ever parsing it as HTML. */
  function highlighted(text) {
    const value = String(text);
    const q = state.q.trim().toLowerCase();
    if (!q) return [value];
    const parts = [];
    const lower = value.toLowerCase();
    let from = 0;
    let at = lower.indexOf(q);
    while (at >= 0) {
      parts.push(value.slice(from, at), el('mark', null, value.slice(at, at + q.length)));
      from = at + q.length;
      at = lower.indexOf(q, from);
    }
    parts.push(value.slice(from));
    return parts;
  }

  function badge(text, tone) {
    return el('span', { class: `badge badge-${tone}` }, text);
  }

  function sourceTag(source) {
    const [text, className] = SOURCES[source] || [source, 'tag'];
    return el('span', { class: className }, text);
  }

  function describe(entry) {
    switch (entry.kind) {
      case 'view':
        return {
          main: ['Opened ', el('b', null, highlighted(entry.label || entry.name))],
          sub: entry.label ? [el('code', null, highlighted(entry.name))] : null
        };
      case 'click':
        return {
          main: ['Clicked ', el('b', null, highlighted(entry.label || entry.name))],
          sub: entry.label ? [el('code', null, highlighted(entry.name))] : null
        };
      case 'change':
        return {
          main: ['Changed ', el('b', null, highlighted(entry.label || entry.name))],
          sub: ['Value not recorded', entry.label ? [' · ', el('code', null, highlighted(entry.name))] : null]
        };
      case 'response': {
        const status = entry.status;
        const tone = status === 0 || status >= 500 ? 'fail' : status >= 400 ? 'hold' : 'ok';
        const text = status === 0 ? 'Request never reached the server'
          : status >= 500 ? 'Server failed'
          : status >= 400 ? 'Server turned it down'
          : 'Server accepted it';
        return {
          tone,
          main: [text],
          sub: [el('code', null, highlighted(entry.name)), entry.requestId ? `Request ${entry.requestId}` : null],
          badge: badge(status === 0 ? 'No response' : `HTTP ${status}`, tone === 'hold' ? 'warn' : tone)
        };
      }
      case 'event': {
        const detail = Object.entries(entry.detail || {}).map(([k, v]) => `${k}: ${v}`);
        if (entry.requestId) detail.unshift(`Request ${entry.requestId}`);
        if (entry.label) detail.unshift(entry.name);
        return {
          tone: 'ok',
          main: entry.label ? [el('b', null, highlighted(entry.label))] : ['Server recorded ', el('b', null, highlighted(entry.name))],
          sub: detail.length ? [detail.join(' · ')] : null
        };
      }
      case 'access':
        return { main: [el('b', null, entry.name), `: ${entry.label}`] };
      case 'gap':
        return {
          tone: 'hold',
          main: [`${entry.missing} ${entry.missing === 1 ? 'step' : 'steps'} missing`],
          sub: ['Often an ad blocker or a dropped connection. Rely on server records for this part.'],
          badge: badge('Gap', 'warn')
        };
      default:
        return { main: [entry.name] };
    }
  }

  function entryRow(entry) {
    const view = describe(entry);
    return el('li', { class: 'entry', 'data-kind': entry.kind, 'data-tone': view.tone },
      el('time', { dateTime: entry.at }, timeFormat.format(new Date(entry.at))),
      el('span', { class: 'node', 'aria-hidden': 'true' }),
      el('div', { class: 'what' },
        el('div', { class: 'what-main' }, view.main),
        view.sub ? el('div', { class: 'what-sub' }, view.sub) : null),
      el('div', { class: 'labels' }, view.badge, entry.source ? sourceTag(entry.source) : null));
  }

  /** Every entry as its own row: used for search, problem filters and the "All steps" view. */
  function flatRows(entries) {
    const rows = [];
    let lastDay = null;
    for (const entry of entries) {
      const day = dayFormat.format(new Date(entry.at));
      if (day !== lastDay) {
        rows.push(el('li', { class: 'day' }, day));
        lastDay = day;
      }
      rows.push(entryRow(entry));
    }
    return rows;
  }

  // Story view: each journey attempt is one block listing the journey's steps in order, page
  // views between journeys fold into one line, and anything else keeps its own row.

  const OUTCOMES = { completed: 'Completed', failed: 'Failed', abandoned: 'Stopped', 'not-saved': 'Not saved', 'in-progress': 'In progress' };

  function laterText(ms) {
    const minutes = Math.round(ms / 60000);
    if (minutes < 2) return null;
    if (minutes < 60) return `${minutes} minutes later`;
    const hours = Math.round(minutes / 60);
    if (hours < 24) return `${hours} hour${hours > 1 ? 's' : ''} later`;
    const days = Math.round(hours / 24);
    return `${days} day${days > 1 ? 's' : ''} later`;
  }

  function capitalize(text) {
    return text.charAt(0).toUpperCase() + text.slice(1);
  }

  function inAttempt(entry, attempt) {
    if (entry.seq !== null && entry.seq !== undefined) return attempt.seqs.includes(entry.seq);
    return entry.type === 'gap' && attempt.missing > 0 && entry.at >= attempt.startedAt && entry.at <= attempt.endedAt;
  }

  function segmentsFor(trail) {
    const segments = [];
    const shown = new Set();
    for (const entry of trail.entries) {
      if (entry.kind === 'access') continue;
      const attempt = trail.journeys.find((a) => inAttempt(entry, a));
      if (attempt) {
        if (!shown.has(attempt)) {
          shown.add(attempt);
          segments.push({ type: 'journey', attempt, start: attempt.startedAt, end: attempt.endedAt });
        }
        continue;
      }
      const last = segments[segments.length - 1];
      if (entry.kind === 'view') {
        if (last && last.type === 'browse') {
          last.items.push(entry);
          last.end = entry.at;
        } else {
          segments.push({ type: 'browse', items: [entry], start: entry.at, end: entry.at });
        }
        continue;
      }
      segments.push({ type: 'entry', entry, start: entry.at, end: entry.at });
    }
    return segments;
  }

  function beatRow(attempt, beat, index, changes) {
    const notes = changes.map((change) => `Changed “${change.label || change.name}”`);
    if (!beat.server && beat.tries > 1) notes.push(`Tried ${beat.tries} times`);
    if (beat.server && beat.requestId) notes.push(el('code', null, beat.requestId));
    if (beat.state === 'todo') notes.push(attempt.outcome === 'in-progress' ? 'Not yet' : beat.server ? 'Never recorded' : 'Never happened');
    const failure = beat.state === 'failed' && attempt.failure
      ? el('span', { class: 'beat-error' },
        capitalize(attempt.failure.reason) + (attempt.failure.requestId ? ` · ${attempt.failure.requestId}` : ''))
      : null;
    return el('li', { class: 'beat', 'data-state': beat.state },
      el('span', { class: 'beat-icon', 'aria-hidden': 'true' },
        beat.state === 'done' ? '✓' : beat.state === 'failed' ? '✕' : String(index + 1)),
      el('div', { class: 'beat-body' },
        el('span', { class: 'beat-says' }, beat.says),
        notes.length ? el('span', { class: 'beat-note' }, notes.flatMap((n, i) => (i ? [' · ', n] : [n]))) : null,
        beat.server && beat.state === 'done' ? el('span', null, el('span', { class: 'tag tag-server' }, 'Server record')) : null,
        failure),
      el('time', beat.at ? { dateTime: beat.at } : null, beat.at ? timeFormat.format(new Date(beat.at)) : ''));
  }

  function storyBlock(attempt) {
    // Fields changed during the attempt show under the step they came before.
    const changes = attempt.beats.map(() => []);
    for (const entry of state.trail.entries) {
      if (entry.kind !== 'change' || !inAttempt(entry, attempt)) continue;
      const next = attempt.beats.findIndex((beat) => beat.at && beat.at >= entry.at);
      changes[next >= 0 ? next : Math.max(attempt.reached - 1, 0)].push(entry);
    }
    const beats = attempt.beats.map((beat, i) => beatRow(attempt, beat, i, changes[i]));
    if (attempt.missing > 0) {
      beats.splice(attempt.reached, 0, el('li', { class: 'beat', 'data-state': 'gap' },
        el('span', { class: 'beat-icon', 'aria-hidden': 'true' }, '!'),
        el('div', { class: 'beat-body' },
          el('span', { class: 'beat-says' }, `${attempt.missing} ${attempt.missing === 1 ? 'step' : 'steps'} missing`),
          el('span', { class: 'beat-note' }, 'Often an ad blocker or a dropped connection')),
        el('time', null, '')));
    }
    return el('li', { class: 'story', 'data-outcome': attempt.outcome },
      el('div', { class: 'story-head' },
        el('span', { class: 'story-name' }, attempt.name),
        el('span', { class: 'outcome', 'data-outcome': attempt.outcome }, OUTCOMES[attempt.outcome] || attempt.outcome),
        el('time', { dateTime: attempt.startedAt }, timeFormat.format(new Date(attempt.startedAt)))),
      el('ol', { class: 'beats' }, beats));
  }

  function browseLine(segment) {
    const crumbs = segment.items.map((entry) => el('span', { class: 'crumb' },
      entry.label || entry.name, entry.label ? el('code', { class: 'crumb-path' }, entry.name) : null, el('time', { dateTime: entry.at }, timeFormat.format(new Date(entry.at)))));
    return el('li', { class: 'browse' },
      el('span', { class: 'browse-label' }, 'Browsing'),
      crumbs.flatMap((crumb, i) => (i ? [el('span', { class: 'crumb-sep', 'aria-hidden': 'true' }, '→'), crumb] : [crumb])));
  }

  function storyRows(trail) {
    const rows = [];
    let previous = null;
    for (const segment of segmentsFor(trail)) {
      const day = dayFormat.format(new Date(segment.start));
      const newDay = !previous || day !== dayFormat.format(new Date(previous.end));
      const later = previous ? laterText(Date.parse(segment.start) - Date.parse(previous.end)) : null;
      if (newDay || (later && segment.type !== 'entry')) {
        rows.push(el('li', { class: 'day' }, newDay ? day : null,
          later ? el('span', { class: 'later' }, later) : null));
      }
      rows.push(segment.type === 'journey' ? storyBlock(segment.attempt)
        : segment.type === 'browse' ? browseLine(segment) : entryRow(segment.entry));
      previous = segment;
    }
    return rows;
  }

  function renderTimeline() {
    const trail = state.trail;
    const filtering = state.q.trim() !== '' || state.problems;
    const flat = filtering || state.all;
    const rows = flat ? flatRows(trail.entries) : storyRows(trail);
    if (!rows.length) {
      rows.push(el('li', { class: 'none' },
        filtering ? 'No steps match. Clear the search or filters to see the whole trail.' : 'No steps in this range.'));
    }
    els.timeline.replaceChildren(...rows);
    els.timeline.dataset.view = flat ? 'flat' : 'story';
    const journeys = trail.journeys.length;
    els.count.textContent = filtering
      ? `${trail.entries.length} of ${trail.total} entries match`
      : state.all ? `${trail.total} entries`
      : `${journeys} ${journeys === 1 ? 'journey' : 'journeys'} · ${trail.total} entries`;
    els.all.hidden = filtering;
  }

  function render(trail) {
    state.trail = trail;
    els.empty.hidden = true;
    els.attention.hidden = true;
    els.recent.hidden = true;
    els.result.hidden = false;
    els['crumb-account'].textContent = trail.account;
    els['title-account'].textContent = `Account ${trail.account}`;
    const lastDay = new Date(new Date(trail.to).getTime() - 1);
    els.range.textContent = `${shortDay.format(new Date(trail.from))} – ${shortDay.format(lastDay)}`;

    els.verdict.dataset.tone = trail.summary.tone;
    els['verdict-icon'].textContent = ICONS[trail.summary.tone] || '?';
    els['verdict-title'].textContent = trail.summary.title;
    els['verdict-detail'].textContent = trail.summary.detail;
    els.facts.replaceChildren(...trail.summary.facts.map((fact) =>
      el('div', { class: 'stat', 'data-state': fact.state },
        el('span', { class: 'stat-label' }, fact.label),
        el('span', { class: 'stat-value' }, fact.value))));

    const intact = trail.chain.intact;
    els['chain-pill'].dataset.intact = String(intact);
    els['chain-pill'].textContent = intact ? 'Evidence intact' : 'Integrity check failed';
    els.hold.hidden = trail.chain.intact && trail.chain.checked === 0;
    els.hold.textContent = trail.hold ? 'Release hold' : 'Hold for dispute';
    els['hold-text'].textContent = trail.hold
      ? `On hold by ${trail.hold.by} since ${shortDay.format(new Date(trail.hold.at))}` : '';
    els.chain.dataset.intact = String(intact);
    els.chain.textContent = intact
      ? 'No step has been changed, removed or reordered since it was recorded.'
      : trail.chain.problem;
    els['chain-checked'].textContent = String(trail.chain.checked);
    els.ticket.textContent = trail.summary.ticket;
    renderTimeline();
  }

  let requestId = 0;
  async function load() {
    if (!state.account) return;
    const params = new URLSearchParams({ tz: zone });
    if (state.from) params.set('from', state.from);
    if (state.to) params.set('to', state.to);
    els.record.href = `/api/support/accounts/${encodeURIComponent(state.account)}/record?${params}`;
    if (state.q.trim()) params.set('q', state.q.trim());
    if (state.problems) params.set('problems', 'true');
    const current = ++requestId;
    els.error.hidden = true;
    els.submit.disabled = true;
    els.timeline.setAttribute('aria-busy', 'true');
    try {
      const response = await fetch(`/api/support/accounts/${encodeURIComponent(state.account)}/trail?${params}`, {
        headers: { Accept: 'application/json' }
      });
      const body = await response.json().catch(() => ({}));
      if (current !== requestId) return;
      if (!response.ok) throw new Error(body.error || `The server answered ${response.status}.`);
      render(body);
    } catch (error) {
      if (current !== requestId) return;
      els.error.textContent = error.message;
      els.error.hidden = false;
    } finally {
      if (current === requestId) {
        els.submit.disabled = false;
        els.timeline.setAttribute('aria-busy', 'false');
      }
    }
  }

  /** Shows failing actions across accounts on the start screen. A failure here never blocks a lookup. */
  async function loadAlerts() {
    try {
      const response = await fetch('/api/support/alerts', { headers: { Accept: 'application/json' } });
      if (!response.ok) return;
      const { alerts } = await response.json();
      els['alert-list'].replaceChildren(...alerts.map((alert) => el('li', null,
        el('a', { class: 'attention-item', href: `?account=${encodeURIComponent(alert.example)}`, 'data-tone': alert.tone },
          el('b', null, alert.title),
          el('span', null, alert.detail),
          el('span', { class: 'meta' }, `Latest ${whenFormat.format(new Date(alert.lastAt))}. Open account ${alert.example}`)))));
      els['no-alerts'].hidden = alerts.length > 0;
      els.attention.hidden = !els.result.hidden;
    } catch {
      // The start screen still works without alerts.
    }
  }

  /** Lists the accounts this rep opened lately, so they can get back to a customer quickly. */
  async function loadRecent() {
    try {
      const response = await fetch('/api/support/recent', { headers: { Accept: 'application/json' } });
      if (!response.ok) return;
      const { accounts } = await response.json();
      els['recent-list'].replaceChildren(...accounts.map((opened) => el('li', null,
        el('a', { class: 'recent-item', href: `?account=${encodeURIComponent(opened.account)}` },
          el('b', null, opened.account),
          el('span', { class: 'meta' }, `Opened ${whenFormat.format(new Date(opened.at))}`)))));
      els.recent.hidden = !accounts.length || !els.result.hidden;
    } catch {
      // The start screen still works without the list.
    }
  }

  function syncUrl() {
    const params = new URLSearchParams();
    if (state.account) params.set('account', state.account);
    if (state.from) params.set('from', state.from);
    if (state.to) params.set('to', state.to);
    history.replaceState(null, '', params.toString() ? `?${params}` : location.pathname);
  }

  function toast(message) {
    els.toast.textContent = message;
    els.toast.hidden = false;
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => { els.toast.hidden = true; }, 1800);
  }

  els.zone.textContent = zone;

  els.lookup.addEventListener('submit', (event) => {
    event.preventDefault();
    state.account = els.account.value.trim();
    state.from = els.from.value;
    state.to = els.to.value;
    syncUrl();
    load();
  });

  let searchTimer;
  els.search.addEventListener('input', () => {
    state.q = els.search.value;
    clearTimeout(searchTimer);
    searchTimer = setTimeout(load, 250);
  });

  els.problems.addEventListener('click', () => {
    state.problems = !state.problems;
    els.problems.setAttribute('aria-pressed', String(state.problems));
    load();
  });

  els.all.addEventListener('click', () => {
    state.all = !state.all;
    els.all.setAttribute('aria-pressed', String(state.all));
    if (state.trail) renderTimeline();
  });

  els.hold.addEventListener('click', async () => {
    if (!state.trail) return;
    const held = Boolean(state.trail.hold);
    if (held && !confirm('Release the hold? Steps past the retention period are then deleted for good.')) return;
    els.hold.disabled = true;
    try {
      const response = await fetch(`/api/support/accounts/${encodeURIComponent(state.trail.account)}/hold`,
        { method: held ? 'DELETE' : 'PUT' });
      if (!response.ok) throw new Error();
      toast(held ? 'Hold released' : 'On hold: old steps will be kept');
      await load();
    } catch {
      toast('The hold was not changed. Try again.');
    } finally {
      els.hold.disabled = false;
    }
  });

  els.copy.addEventListener('click', async () => {
    if (!state.trail) return;
    try {
      await navigator.clipboard.writeText(state.trail.summary.ticket);
      toast('Summary copied to clipboard');
    } catch {
      toast('Copying is blocked in this browser');
    }
  });

  const initial = new URLSearchParams(location.search);
  if (initial.get('account')) {
    els.account.value = state.account = initial.get('account');
    els.from.value = state.from = initial.get('from') || '';
    els.to.value = state.to = initial.get('to') || '';
    load();
  } else {
    loadAlerts();
    loadRecent();
  }
})();
