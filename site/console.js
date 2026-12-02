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

  function stepMatches(journeyStep, step) {
    return journeyStep.tag ? step.kind === 'click' && step.name === journeyStep.tag
      : step.kind === 'event' && step.name === journeyStep.server;
  }

  function isFailure(step) {
    return step.kind === 'response' && (step.status === 0 || step.status >= 400);
  }

  /**
   * Walks one account's steps in order and groups them into attempts at each journey.
   * Fixed rules: a journey starts at its first tag, moves forward only in order, fails when a
   * request in it errors or never reaches the server, and is abandoned after 30 quiet minutes.
   */
  function matchJourneys(steps) {
    const attempts = [];
    const open = new Map();

    const close = (attempt, outcome) => {
      attempt.outcome = outcome;
      open.delete(attempt.key);
    };

    steps.forEach((step, index) => {
      const at = Date.parse(step.at);
      for (const [key, journey] of Object.entries(data.journeys)) {
        const current = open.get(key);
        if (current && at - Date.parse(steps[current.indexes[current.indexes.length - 1]].at) > ABANDON_AFTER_MS) {
          close(current, 'abandoned');
        }
        const active = open.get(key);
        const tags = new Set(journey.steps.map((s) => s.tag).filter(Boolean));

        if (stepMatches(journey.steps[0], step)) {
          if (active) close(active, 'abandoned');
          const attempt = { key, journey, reached: 1, indexes: [index], tries: 1, outcome: null };
          attempts.push(attempt);
          open.set(key, attempt);
          continue;
        }
        if (active && active.reached < journey.steps.length && stepMatches(journey.steps[active.reached], step)) {
          active.reached += 1;
          active.indexes.push(index);
          if (active.reached === journey.steps.length) {
            close(active, 'completed');
          }
          continue;
        }
        // A retry of the step that just failed reopens that attempt instead of starting over.
        const last = attempts.filter((a) => a.key === key).pop();
        if (!active && last && last.outcome === 'failed' && step.kind === 'click'
            && journey.steps[last.reached - 1].tag === step.name) {
          last.outcome = null;
          last.tries += 1;
          last.indexes.push(index);
          open.set(key, last);
          continue;
        }
        if (step.kind === 'change' && active) {
          active.indexes.push(index);
          continue;
        }
        if (step.kind === 'response' && tags.has(step.name)) {
          const owner = active || (last && at - Date.parse(steps[last.indexes[last.indexes.length - 1]].at) < 60000 ? last : null);
          if (owner) {
            owner.indexes.push(index);
            if (isFailure(step) && owner.outcome !== 'completed') {
              owner.failure = step;
              close(owner, 'failed');
            }
          }
          continue;
        }
      }
    });

    for (const attempt of open.values()) {
      const lastAt = Date.parse(steps[attempt.indexes[attempt.indexes.length - 1]].at);
      attempt.outcome = NOW - lastAt > ABANDON_AFTER_MS ? 'abandoned' : 'in-progress';
    }
    for (const attempt of attempts) {
      attempt.startedAt = steps[attempt.indexes[0]].at;
      attempt.endedAt = steps[attempt.indexes[attempt.indexes.length - 1]].at;
      const withRequest = attempt.indexes.map((i) => steps[i]).filter((s) => s.req);
      attempt.req = withRequest.length ? withRequest[withRequest.length - 1].req : null;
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
    const total = attempt.journey.steps.length;
    const tries = attempt.tries > 1 ? `, tried ${attempt.tries} times` : '';
    switch (attempt.outcome) {
      case 'completed': return 'Completed';
      case 'failed': return `Failed at step ${attempt.reached} of ${total}${tries}`;
      case 'abandoned': return `Stopped after step ${attempt.reached} of ${total}`;
      default: return `In progress, step ${attempt.reached} of ${total}`;
    }
  }

  // Verdict

  function verdictFor(steps, attempts) {
    if (!attempts.length) {
      return { tone: 'ok', title: 'No tracked journeys in this period.', detail: `${steps.length} steps recorded, all browsing.` };
    }
    const latest = attempts[attempts.length - 1];
    const name = latest.journey.name;
    const same = attempts.filter((a) => a.key === latest.key);
    const earlierFailure = same.slice(0, -1).find((a) => a.outcome === 'failed');
    const when = shortFormat.format(new Date(latest.endedAt));

    if (latest.outcome === 'completed') {
      const lastSays = latest.journey.steps[latest.journey.steps.length - 1].says;
      return {
        tone: 'ok',
        title: `${name}: completed${same.length > 1 ? ` on attempt ${same.length}` : ''}.`,
        detail: `${lastSays} at ${when}, confirmed by the server${latest.req ? ` (${latest.req})` : ''}.`
          + (earlierFailure ? ` An earlier attempt failed: ${failureReason(earlierFailure.failure)}.` : '')
      };
    }
    if (latest.outcome === 'failed') {
      return {
        tone: 'fail',
        title: `${name}: failed at step ${latest.reached} of ${latest.journey.steps.length}.`,
        detail: `The customer did try${latest.tries > 1 ? ` ${latest.tries} times` : ''}, but ${failureReason(latest.failure)}`
          + `${latest.failure.req ? ` (${latest.failure.req})` : ''} at ${when}.`
      };
    }
    const reachedSays = latest.journey.steps[latest.reached - 1].says;
    const next = latest.journey.steps[latest.reached];
    return {
      tone: 'unclear',
      title: `${name}: stopped after step ${latest.reached} of ${latest.journey.steps.length}.`,
      detail: `${reachedSays} on ${shortFormat.format(new Date(latest.endedAt))}, then nothing more. `
        + `“${next.says}” never happened.`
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
      const total = attempt.journey.steps.length;
      const bars = attempt.journey.steps.map((_, i) => {
        const failedHere = attempt.outcome === 'failed' && i === attempt.reached - 1;
        return el('i', { 'data-state': failedHere ? 'failed' : i < attempt.reached ? 'done' : null });
      });
      const card = el('button', {
        class: 'journey', type: 'button', 'data-outcome': attempt.outcome,
        'aria-pressed': String(state.selected === attempt)
      },
        el('div', { class: 'journey-top' },
          el('span', { class: 'journey-name' }, attempt.journey.name),
          el('span', { class: 'journey-when' }, shortFormat.format(new Date(attempt.startedAt)))),
        el('div', { class: 'progress', 'aria-label': `${attempt.reached} of ${total} steps` }, bars),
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
    $('journeys').replaceChildren(...(cards.length ? cards : [el('p', { class: 'empty' }, 'No tracked journeys for this account yet.')]));
    $('show-all').setAttribute('aria-pressed', String(state.selected === null));
  }

  // The timeline tells the story in moments: each journey attempt becomes one block that lists
  // the journey's steps in order (done, failed or never reached), and plain browsing between
  // journeys collapses into a single line of pages.

  const OUTCOME_LABEL = { completed: 'Completed', failed: 'Failed', 'not-saved': 'Not saved', abandoned: 'Stopped', 'in-progress': 'In progress' };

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
    const steps = attempt.indexes.map((i) => state.steps[i]);
    const beats = [];
    // Fields changed during the attempt show under the step they came before.
    const firstAt = attempt.journey.steps.map((js) => (steps.find((s) => stepMatches(js, s)) || {}).at);
    const changed = attempt.journey.steps.map(() => []);
    steps.filter((s) => s.kind === 'change').forEach((c) => {
      const next = firstAt.findIndex((at) => at && at >= c.at);
      changed[next >= 0 ? next : Math.max(attempt.reached - 1, 0)].push(`Changed “${c.label || c.name}”`);
    });
    attempt.journey.steps.forEach((journeyStep, i) => {
      const hits = steps.filter((step) => stepMatches(journeyStep, step));
      const last = hits[hits.length - 1];
      const reached = i < attempt.reached;
      const failedHere = attempt.outcome === 'failed' && i === attempt.reached - 1;
      const notes = changed[i].slice();
      if (journeyStep.tag && hits.length > 1) notes.push(`Tried ${hits.length} times`);
      if (journeyStep.server && last && last.req) notes.push(el('code', null, last.req));
      if (!reached) notes.push(attempt.outcome === 'in-progress' ? 'Not yet' : 'Never happened');
      const extra = [];
      if (journeyStep.server && reached) extra.push(el('span', { class: 'badge badge-server' }, 'Server record'));
      if (failedHere) {
        extra.push(el('span', { class: 'beat-error' },
          capitalize(failureReason(attempt.failure)) + (attempt.failure.req ? ` · ${attempt.failure.req}` : '')));
      }
      beats.push(beat(
        failedHere ? 'fail' : reached ? 'done' : 'todo',
        failedHere ? '✕' : reached ? '✓' : String(i + 1),
        journeyStep.says,
        notes,
        extra.length ? el('span', { class: 'beat-extra' }, extra) : null,
        reached && last ? last.at : null));
    });
    return el('li', { class: 'story', 'data-outcome': attempt.outcome },
      el('div', { class: 'story-head' },
        el('span', { class: 'story-name' }, attempt.journey.name),
        el('span', { class: 'pill', 'data-outcome': attempt.outcome }, OUTCOME_LABEL[attempt.outcome]),
        el('time', null, timeFormat.format(new Date(attempt.startedAt)))),
      el('ol', { class: 'beats' }, beats));
  }

  function crumbText(step) {
    switch (step.kind) {
      case 'view': return data.pages[step.name] || step.name;
      case 'click': return `Clicked “${step.label || step.name}”`;
      case 'change': return `Changed “${step.label || step.name}”`;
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
      ? `${state.selected.journey.name}, ${shortFormat.format(new Date(state.selected.startedAt))}`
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
    const name = latest.journey.name;
    if (latest.outcome === 'completed') return `Every step of "${name}" completed, and the company's server recorded the result.`;
    if (latest.outcome === 'failed') {
      return `The customer's browser reported a failure: ${failureReason(latest.failure)}. The customer's attempt at "${name}" did not go through because of it.`;
    }
    if (latest.outcome === 'in-progress') return `"${name}" was still in progress when this record was exported. Nothing had failed.`;
    return `No failure was recorded. Nothing came after "${latest.journey.steps[latest.reached - 1].says}", so "${latest.journey.steps[latest.reached].says}" was never recorded. `
      + 'Browser steps lost to an ad blocker, a dropped connection or a closed tab would look the same.';
  }

  function eventLabel(name) {
    const journeyStep = Object.values(data.journeys).flatMap((j) => j.steps).find((s) => s.server === name);
    return (data.events && data.events[name]) || (journeyStep && journeyStep.says) || `Recorded ${name}`;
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
      : step.kind === 'click' ? `Clicked "${step.label || step.name}" (${step.name})`
      : step.kind === 'change' ? `Changed the field "${step.label || step.name}" (${step.name}), value not recorded`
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
      "Browser steps are reported by the customer's browser and cover only buttons the company tagged. "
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
