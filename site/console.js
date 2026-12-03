'use strict';

// Shows the real support page (inside the demo, only its story) with answers recorded from a real server (record.mjs).
(async function () {
  const home = '../server/src/main/resources/static/support/';
  const { recorded } = window;
  const params = new URLSearchParams(location.search);
  const find = (path) => (params.has('edited') && path.startsWith(`accounts/${params.get('account')}/`) ? `edited/${path}` : path);
  document.getElementById('recorded').textContent = recorded.day;
  if (window.top !== window) document.querySelector('.preview').remove();
  const html = await (await fetch(`${home}index.html`)).text();

  // The recorded sentences carry times in UTC, so the page uses it too.
  const { DateTimeFormat } = Intl;
  Intl.DateTimeFormat = function (locale, options) { return new DateTimeFormat(locale, { timeZone: 'UTC', ...options }); };

  window.fetch = async (url, { method = 'GET' } = {}) => {
    const path = find(decodeURIComponent(String(url).split('?')[0].replace('/api/support/', '')));
    if (method !== 'GET') {
      // The server stores holds and records them in the trail; here they live until the page closes.
      const trail = recorded[path.replace('hold', 'trail')];
      const at = new Date().toISOString();
      trail.hold = method === 'PUT' ? { by: 'admin', at } : null;
      trail.chain.checked += trail.chain.intact ? 1 : 0;
      trail.entries.push({ kind: 'access', source: 'system', name: 'admin', label: trail.hold ? 'Put this trail on hold' : 'Released the hold', at });
      return new Response(null, { status: 204 });
    }
    if (/[?&](from|to)=/.test(url)) return Response.json({ error: 'This demo holds one recorded period. Clear the dates.' }, { status: 400 });
    return path in recorded ? Response.json(recorded[path])
      : Response.json({ error: 'This preview has the accounts demo-4812, demo-2291, demo-7350 and demo-3377.' }, { status: 404 });
  };

  document.addEventListener('click', (event) => {
    if (event.target.id !== 'record') return;
    event.preventDefault();
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([recorded[find(event.target.pathname.replace('/api/support/', ''))]], { type: 'text/plain' }));
    link.download = 'record.txt';
    link.click();
  });

  const page = new DOMParser().parseFromString(html, 'text/html');
  page.querySelector('.brand').href = 'console.html';
  page.querySelector('#setup').href = `${home}setup.html`;
  page.querySelector('#setup').target = '_top';
  if (window.top !== window) { // The demo opens the accounts.
    document.documentElement.classList.add('framed');
    page.querySelector('#empty p').textContent = 'The customer’s trail opens here.';
    page.querySelector('#setup').parentElement.remove();
  }
  const style = document.createElement('link');
  style.rel = 'stylesheet';
  style.href = `${home}app.css`;
  await new Promise((resolve) => { style.onload = resolve; document.head.append(style); });
  document.body.append(...page.body.childNodes);
  for (const src of [`${home}app.js`, 'tour.js']) {
    const script = document.createElement('script');
    script.src = src;
    script.async = false;
    document.body.append(script);
  }
  if (window.top !== window) { // The whole story shows at once, with nothing to scroll.
    const fit = () => {
      document.body.style.zoom = 1;
      document.body.style.zoom = Math.max(0.7, Math.min(1, (window.innerHeight - 2) / document.querySelector('main').scrollHeight));
    };
    new MutationObserver(fit).observe(document.querySelector('main'), { childList: true, subtree: true, attributes: true });
    window.addEventListener('resize', fit);
  }
})();
