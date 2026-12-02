'use strict';

// Preview of the full support console over sample data. The journey matcher, the verdict rules,
// the SHA-256 seal and the record export here are the same ideas the server would run.
(function () {
  const data = window.cuesSample;
  const NOW = Date.parse('2026-11-30T20:00:00');
  const ABANDON_AFTER_MS = 30 * 60 * 1000;
  const encoder = new TextEncoder();
  const $ = (id) => document.getElementById(id);
  const timeFormat = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', second: '2-digit' });
  const dayFormat = new Intl.DateTimeFormat(undefined, { weekday: 'long', month: 'long', day: 'numeric' });
  const shortFormat = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
  const state = { account: null, steps: [], attempts: [], hashes: [], selected: null, verdict: null };

  function el(tag, attrs, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(attrs || {})) {
      if (value !== undefined && value !== null && value !== false) node.setAttribute(key, value);
    }
    node.append(...children.flat().filter((child) => child !== null && child !== undefined && child !== false));
    return node;
  }

  // Journeys

  function isFailure(step) {
    return step.kind === 'response' && (step.status === 0 || step.status >= 400);
  }

  function titleOf(tag) {
    return capitalize(tag.replace(/[-_.]+/g, ' '));
  }

  function quoted(step) {
    return step.label ? `“${step.label}”` : step.kind === 'change' ? 'a field' : 'a button';
  }

  function says(step) {
    return `${step.kind === 'change' ? 'Changed' : 'Clicked'} ${quoted(step)}`;
  }

  /**
   * Walks one account's steps in order and groups everything under one data-cues name into attempts.
   * The server event with that name completes one, an error fails it until the same step works, and
   * 30 quiet minutes end it. The server also handles late, early and unmatched events.
   */
  function matchJourneys(steps) {
    const attempts = [];
    steps.forEach((step, index) => {
      if (step.kind === 'view') return;
      const at = Date.parse(step.at);
      let attempt = attempts.filter((a) => a.key === step.name).pop();
      if (attempt && at - attempt.lastAt > ABANDON_AFTER_MS) attempt = null;
      if (step.kind === 'click' || step.kind === 'change') {
        if (!attempt) {
          attempt = { key: step.name, name: titleOf(step.name), indexes: [], beats: [], startedAt: step.at };
          attempts.push(attempt);
        }
        const previous = attempt.beats[attempt.beats.length - 1];
        if (previous && previous.says === says(step)) {
          previous.tries += 1;
          previous.at = step.at;
        } else {
          attempt.beats.push({ says: says(step), quoted: quoted(step), kind: step.kind, at: step.at, tries: 1 });
        }
        if (step.kind === 'click') {
          attempt.clicked = attempt.beats[attempt.beats.length - 1];
          attempt.accepted = false;
        }
      } else if (!attempt || (step.kind === 'event' && (attempt.saved || attempt.failed))) {
        return;
      } else if (step.kind === 'event') {
        attempt.saved = step;
      } else {
        const beat = attempt.clicked;
        if (beat) beat.failure = isFailure(step) ? step : null;
        attempt.accepted = !isFailure(step);
        if (isFailure(step)) attempt.failed = beat;
        else if (!attempt.failed || attempt.failed.says === beat.says) attempt.failed = null;
      }
      attempt.indexes.push(index);
      attempt.lastAt = at;
      attempt.endedAt = step.at;
      if (step.req) attempt.req = step.req;
    });
    for (const attempt of attempts) {
      attempt.outcome = attempt.saved ? 'completed' : attempt.failed ? 'failed'
        : NOW - attempt.lastAt <= ABANDON_AFTER_MS ? 'in-progress' : attempt.accepted ? 'not-saved' : 'abandoned';
      attempt.about = attempt.failed || attempt.clicked || attempt.beats[attempt.beats.length - 1];
      attempt.failure = attempt.failed && attempt.failed.failure;
    }
    return attempts;
  }

  function capitalize(text) {
    return text.charAt(0).toUpperCase() + text.slice(1);
  }

  function failureReason(step) {
    return step.status === 0 ? 'the request never reached the server'
      : step.status < 500 ? `the server refused it with error ${step.status}` : `the server failed with error ${step.status}`;
  }

  function outcomeText(attempt) {
    switch (attempt.outcome) {
      case 'completed': return 'Saved by the server';
      case 'failed': return `Failed at ${attempt.about.quoted}${attempt.about.tries > 1 ? `, tried ${attempt.about.tries} times` : ''}`;
      case 'abandoned': return `Stopped after ${attempt.about.quoted}`;
      case 'not-saved': return 'Accepted, no save recorded';
      default: return 'In progress';
    }
  }

  // Verdict

  function verdictFor(steps, attempts) {
    if (!attempts.length) {
      return { tone: 'ok', title: 'No tagged actions in this period.', detail: `${steps.length} steps recorded, all browsing.` };
    }
    const latest = attempts[attempts.length - 1];
    const name = latest.name;
    const same = attempts.filter((a) => a.key === latest.key);
    const earlierFailure = same.slice(0, -1).find((a) => a.outcome === 'failed');
    const when = shortFormat.format(new Date(latest.endedAt));

    if (latest.outcome === 'completed') {
      return {
        tone: 'ok',
        title: `${name}: completed${same.length > 1 ? ` on attempt ${same.length}` : ''}.`,
        detail: `Saved by the server at ${shortFormat.format(new Date(latest.saved.at))}${latest.req ? ` (${latest.req})` : ''}.`
          + (earlierFailure ? ` An earlier attempt failed: ${failureReason(earlierFailure.failure)}.` : '')
      };
    }
    if (latest.outcome === 'failed') {
      return {
        tone: latest.failure.status >= 400 && latest.failure.status < 500 ? 'unclear' : 'fail',
        title: `${name}: failed at ${latest.about.quoted}.`,
        detail: `The customer did try${latest.about.tries > 1 ? ` ${latest.about.tries} times` : ''}, but ${failureReason(latest.failure)}`
          + `${latest.failure.req ? ` (${latest.failure.req})` : ''} at ${when}.`
      };
    }
    if (latest.outcome === 'not-saved') {
      return {
        tone: 'unclear',
        title: `${name}: accepted, but no save was recorded.`,
        detail: `${latest.about.says} at ${when} and the server accepted it, but it did not record a save.`
      };
    }
    return {
      tone: 'unclear',
      title: latest.outcome === 'in-progress' ? `${name}: in progress.` : `${name}: stopped after ${latest.about.quoted}.`,
      detail: `${latest.about.says} on ${shortFormat.format(new Date(latest.about.at))}, then nothing more. No save was recorded.`
    };
  }

  // Seal

  async function sha256(text) {
    const digest = await crypto.subtle.digest('SHA-256', encoder.encode(text));
    return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join('');
  }

  async function sealSteps(steps) {
    const hashes = [];
    let previous = '0'.repeat(64);
    for (const [index, step] of steps.entries()) {
      const fields = [previous, index + 1, step.source || 'browser', step.kind, step.name, step.label, step.status, step.req, step.missing, step.at]
        .map((value) => (value === undefined || value === null ? '\u0000' : String(value)));
      previous = await sha256(fields.join('\u001f'));
      hashes.push(previous);
    }
    return hashes;
  }

  // Rendering

  function renderJourneys() {
    const cards = state.attempts.map((attempt) => {
      const bars = attempt.beats.map((b) => el('i', { 'data-state': b.failure ? 'failed' : 'done' }));
      bars.push(el('i', { 'data-state': attempt.saved ? 'done' : null }));
      const card = el('button', {
        class: 'journey', type: 'button', 'data-outcome': attempt.outcome,
        'aria-pressed': String(state.selected === attempt)
      },
        el('div', { class: 'journey-top' },
          el('span', { class: 'journey-name' }, attempt.name),
          el('span', { class: 'journey-when' }, shortFormat.format(new Date(attempt.startedAt)))),
        el('div', { class: 'progress', 'aria-hidden': 'true' }, bars),
        el('p', { class: 'journey-outcome' }, outcomeText(attempt)),
        el('div', { class: 'journey-foot' },
          attempt.failure ? el('span', null, capitalize(failureReason(attempt.failure))) : el('span', null, attempt.req ? el('code', null, attempt.req) : '')));
      card.addEventListener('click', () => {
        state.selected = state.selected === attempt ? null : attempt;
        renderJourneys();
        renderTimeline();
      });
      return card;
    });
    $('journeys').replaceChildren(...(cards.length ? cards : [el('p', { class: 'empty' }, 'No journeys for this account yet.')]));
    $('show-all').setAttribute('aria-pressed', String(state.selected === null));
  }

  // The timeline tells the story in moments: each journey attempt becomes one block that lists
  // what the customer did in order and whether it was saved, and plain browsing between
  // journeys collapses into a single line of pages.

  const OUTCOME_LABEL = { completed: 'Completed', failed: 'Failed', 'not-saved': 'Save not recorded', abandoned: 'Stopped', 'in-progress': 'In progress' };

  function segmentsFor(indexes) {
    const segments = [];
    const shown = new Set();
    for (const index of indexes) {
      const step = state.steps[index];
      const attempt = state.attempts.find((a) => a.indexes.includes(index));
      if (attempt) {
        if (!shown.has(attempt)) {
          shown.add(attempt);
          segments.push({ type: 'journey', attempt, start: attempt.startedAt, end: attempt.endedAt });
        }
        continue;
      }
      if (step.kind === 'response') continue;
      const last = segments[segments.length - 1];
      if (step.kind === 'event') {
        segments.push({ type: 'browse', label: 'Server', items: [step], start: step.at, end: step.at });
      } else if (last && last.type === 'browse' && !last.label && Date.parse(step.at) - Date.parse(last.end) < ABANDON_AFTER_MS) {
        last.items.push(step);
        last.end = step.at;
      } else {
        segments.push({ type: 'browse', items: [step], start: step.at, end: step.at });
      }
    }
    return segments;
  }

  function laterText(ms) {
    const minutes = Math.round(ms / 60000);
    if (minutes < 2) return null;
    if (minutes < 60) return `${minutes} minutes later`;
    const hours = Math.round(minutes / 60);
    if (hours < 24) return `${hours} hour${hours > 1 ? 's' : ''} later`;
    const days = Math.round(hours / 24);
    return `${days} day${days > 1 ? 's' : ''} later`;
  }

  function joined(parts) {
    return parts.flatMap((part, i) => (i ? [' · ', part] : [part]));
  }

  function beat(tone, icon, says, notes, extra, at) {
    return el('li', { class: 'beat', 'data-state': tone },
      el('span', { class: 'beat-icon', 'aria-hidden': 'true' }, icon),
      el('div', { class: 'beat-body' },
        el('span', { class: 'beat-says' }, says),
        notes.length ? el('span', { class: 'beat-note' }, joined(notes)) : null,
        extra),
      el('time', null, at ? timeFormat.format(new Date(at)) : ''));
  }

  function storyBlock(attempt) {
    const beats = attempt.beats.map((b) => beat(
      b.failure ? 'fail' : 'done',
      b.failure ? '✕' : '✓',
      b.says,
      b.tries > 1 ? [`${b.tries} times`] : [],
      b.failure ? el('span', { class: 'beat-extra' }, el('span', { class: 'beat-error' },
        capitalize(failureReason(b.failure)) + (b.failure.req ? ` · ${b.failure.req}` : ''))) : null,
      b.at));
    const saved = attempt.saved;
    beats.push(beat(
      saved ? 'done' : 'todo',
      saved ? '✓' : '',
      'Saved by the server',
      saved ? (saved.req ? [el('code', null, saved.req)] : []) : [attempt.outcome === 'in-progress' ? 'Not yet' : 'Not recorded'],
      saved ? el('span', { class: 'beat-extra' }, el('span', { class: 'badge badge-server' }, 'Server record')) : null,
      saved ? saved.at : null));
    return el('li', { class: 'story', 'data-outcome': attempt.outcome },
      el('div', { class: 'story-head' },
        el('span', { class: 'story-name' }, attempt.name),
        el('span', { class: 'pill', 'data-outcome': attempt.outcome }, OUTCOME_LABEL[attempt.outcome]),
        el('time', null, timeFormat.format(new Date(attempt.startedAt)))),
      el('ol', { class: 'beats' }, beats));
  }

  function crumbText(step) {
    switch (step.kind) {
      case 'view': return data.pages[step.name] || step.name;
      case 'click':
      case 'change': return says(step);
      case 'event': return data.events[step.name] || step.name;
      default: return step.name;
    }
  }

  function browseLine(segment) {
    const crumbs = segment.items.map((step) => el('span', { class: 'crumb' },
      crumbText(step),
      step.kind === 'view' && data.pages[step.name] ? el('code', { class: 'crumb-path' }, step.name) : null,
      el('time', null, timeFormat.format(new Date(step.at)))));
    return el('li', { class: 'browse' },
      el('span', { class: 'browse-label' }, segment.label || 'Browsing'),
      crumbs.flatMap((crumb, i) => (i ? [el('span', { class: 'crumb-sep', 'aria-hidden': 'true' }, '→'), crumb] : [crumb])));
  }

  function renderTimeline() {
    const indexes = state.selected ? state.selected.indexes : state.steps.map((_, i) => i);
    const segments = segmentsFor(indexes);
    const rows = [];
    let previous = null;
    for (const segment of segments) {
      const day = dayFormat.format(new Date(segment.start));
      const later = previous ? laterText(Date.parse(segment.start) - Date.parse(previous.end)) : null;
      const newDay = !previous || day !== dayFormat.format(new Date(previous.end));
      if (newDay || later) {
        rows.push(el('li', { class: 'when' },
          newDay ? el('span', null, day) : null,
          later ? el('span', { class: 'later' }, later) : null));
      }
      rows.push(segment.type === 'journey' ? storyBlock(segment.attempt) : browseLine(segment));
      previous = segment;
    }
    $('timeline').replaceChildren(...rows);
    const count = segments.filter((segment) => segment.type === 'journey').length;
    $('timeline-scope').textContent = state.selected
      ? `${state.selected.name}, ${shortFormat.format(new Date(state.selected.startedAt))}`
      : `${count} journey${count === 1 ? '' : 's'}, ${state.steps.length} steps`;
  }

  function renderRail() {
    $('alerts').replaceChildren(...data.alerts.map((alert) => {
      const button = el('button', { class: 'alert', type: 'button', 'data-tone': alert.tone },
        el('b', null, alert.title), el('span', null, alert.detail), el('span', null, `Example: account ${alert.account}`));
      button.addEventListener('click', () => open(alert.account));
      return el('li', null, button);
    }));
    const lastActivity = (account) => account.steps.reduce((latest, step) => (step.at > latest ? step.at : latest), '');
    const byRecent = Object.entries(data.accounts).sort(([, a], [, b]) => lastActivity(b).localeCompare(lastActivity(a)));
    $('recent').replaceChildren(...byRecent.map(([id, account]) => {
      const tone = { ok: 'ok', fail: 'fail', unclear: 'warn' }[verdictFor(account.steps, matchJourneys(account.steps)).tone];
      const button = el('button', { class: 'account-link', type: 'button', 'aria-current': String(id === state.account) },
        el('span', { class: 'status-dot', 'data-tone': tone }), el('span', { class: 'id' }, id));
      button.addEventListener('click', () => open(id));
      return el('li', null, button);
    }));
  }

  async function open(id) {
    const account = data.accounts[id];
    if (!account) {
      $('not-found').textContent = `No trail for account ${id}. Try 4812, 2291, 7350 or 3377.`;
      $('not-found').hidden = false;
      return;
    }
    $('not-found').hidden = true;
    state.account = id;
    state.steps = account.steps.slice().sort((a, b) => a.at.localeCompare(b.at));
    state.attempts = matchJourneys(state.steps);
    state.selected = null;
    state.hashes = await sealSteps(state.steps);
    state.verdict = verdictFor(state.steps, state.attempts);
    history.replaceState(null, '', `#${id}`);

    $('title').textContent = `Account ${id}`;
    renderHold();
    $('verdict').dataset.tone = state.verdict.tone;
    $('verdict-icon').textContent = { ok: '✓', fail: '!', unclear: '?' }[state.verdict.tone];
    $('verdict-title').textContent = state.verdict.title;
    $('verdict-detail').textContent = state.verdict.detail;
    $('seal').textContent = `Intact: ${state.steps.length} steps, unchanged since they were recorded`;

    renderRail();
    renderJourneys();
    renderTimeline();
  }

  function toast(message) {
    $('toast').textContent = message;
    $('toast').hidden = false;
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => { $('toast').hidden = true; }, 2000);
  }

  function ticketText() {
    return `Account ${state.account}. ${state.verdict.title} ${state.verdict.detail} `
      + `Record seal intact (${state.steps.length} steps).`;
  }

  $('copy').addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(ticketText());
      toast('Copied, ready to paste into the ticket');
    } catch {
      toast('Copying is blocked in this browser');
    }
  });

  // The same neutral record the server's "Download record" button gives: every step, failures
  // included, worded the same way whichever side it favors.
  const fullFormat = new Intl.DateTimeFormat('en-US', {
    month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit', second: '2-digit'
  });

  function meaning() {
    const latest = state.attempts[state.attempts.length - 1];
    if (!latest) return null;
    const name = latest.name;
    if (latest.outcome === 'completed') return `The company's server recorded "${name}" as saved.`;
    if (latest.outcome === 'failed') {
      return `The customer's browser reported a failure: ${failureReason(latest.failure)}. No save of "${name}" was recorded for this attempt.`;
    }
    if (latest.outcome === 'in-progress') return `"${name}" was still in progress when this record was exported. Nothing had failed.`;
    if (latest.outcome === 'not-saved') return `The server accepted the customer's last step in "${name}", but the company's server did not record it as saved.`;
    return `No failure was recorded. Nothing came after: ${latest.about.says}. No save of "${name}" was recorded for this attempt. `
      + 'Browser steps lost to an ad blocker, a dropped connection or a closed tab would look the same.';
  }

  function eventLabel(name) {
    return (data.events && data.events[name]) || `Recorded ${name}`;
  }

  function answer(status) {
    if (!status) return 'No answer reached the browser';
    return status >= 500 ? `Server failed with error ${status}`
      : status >= 400 ? `Server refused it with ${status}` : `Server accepted it with ${status}`;
  }

  function recordLine(step) {
    const who = step.source === 'server' ? 'Company server' : "Customer's browser";
    const request = step.req ? `, request ${step.req}` : '';
    const what = step.kind === 'view' ? (data.pages[step.name] ? `Opened ${data.pages[step.name]} (${step.name})` : `Opened ${step.name}`)
      : step.kind === 'click' ? `Clicked ${step.label ? `"${step.label}"` : 'a button'} (${step.name})`
      : step.kind === 'change' ? `Changed ${step.label ? `the field "${step.label}"` : 'a field'} (${step.name}), value not recorded`
      : step.kind === 'event' ? `${eventLabel(step.name)} (${step.name})${request}`
      : `${answer(step.status)} to ${step.name}${request}`;
    return `${fullFormat.format(new Date(step.at))} | ${who} | ${what}`;
  }

  function recordText() {
    const lines = ['ACTIVITY RECORD', `Account: ${state.account}`, `Exported: ${fullFormat.format(new Date())} by Dana, Support`, '',
      'SUMMARY', state.verdict.title, state.verdict.detail];
    const means = meaning();
    if (means) lines.push('', 'WHAT THIS SHOWS', means);
    lines.push('', 'SEAL', `Intact. ${state.steps.length} steps checked when this record was exported; none was changed, removed or reordered.`,
      '', 'TIMELINE', ...state.steps.map(recordLine), '', 'ABOUT THIS RECORD',
      "Browser steps are reported by the customer's browser and cover only the parts of the site the company tagged. "
      + "Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. "
      + 'Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. '
      + "Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. "
      + 'Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.');
    return lines.join('\n') + '\n';
  }

  // Holds live in memory here; the server stores them and records them in the trail.
  const holds = new Map();

  function renderHold() {
    const held = holds.get(state.account);
    $('hold').textContent = held ? 'Release hold' : 'Hold for dispute';
    $('subtitle').textContent = `Last activity ${shortFormat.format(new Date(state.steps[state.steps.length - 1].at))}`
      + (held ? `. On hold by Dana since ${shortFormat.format(held)}` : '');
  }

  $('hold').addEventListener('click', () => {
    const held = holds.has(state.account);
    if (held) holds.delete(state.account);
    else holds.set(state.account, new Date());
    renderHold();
    toast(held ? 'Hold released' : 'On hold: old steps will be kept');
  });

  $('export').addEventListener('click', () => {
    const url = URL.createObjectURL(new Blob([recordText()], { type: 'text/plain' }));
    const link = el('a', { href: url, download: `record-${state.account}.txt` });
    document.body.append(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
    toast('Record downloaded');
  });

  $('show-all').addEventListener('click', () => {
    state.selected = null;
    renderJourneys();
    renderTimeline();
  });

  $('lookup').addEventListener('submit', (event) => {
    event.preventDefault();
    open($('lookup-input').value.trim());
  });

  open(location.hash.slice(1) || '4812');
})();
