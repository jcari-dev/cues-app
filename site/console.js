'use strict';

// Shows the real support page, unchanged, with answers recorded from a real server (record.mjs).
(async function () {
  const home = '../server/src/main/resources/static/support/';
  const { recorded } = window;
  const html = await (await fetch(`${home}index.html`)).text();

  window.fetch = async (url, { method = 'GET' } = {}) => {
    const path = decodeURIComponent(String(url).split('?')[0].replace('/api/support/', ''));
    if (method !== 'GET') {
      // The server stores holds and records them in the trail; here they live until the page closes.
      recorded[path.replace('hold', 'trail')].hold = method === 'PUT' ? { by: 'admin', at: new Date().toISOString() } : null;
      return new Response(null, { status: 204 });
    }
    return path in recorded ? Response.json(recorded[path])
      : Response.json({ error: 'This preview has the accounts demo-4812, demo-2291, demo-7350 and demo-3377.' }, { status: 404 });
  };

  document.addEventListener('click', (event) => {
    if (event.target.id !== 'record') return;
    event.preventDefault();
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([recorded[event.target.pathname.replace('/api/support/', '')]], { type: 'text/plain' }));
    link.download = 'record.txt';
    link.click();
  });

  const page = new DOMParser().parseFromString(html, 'text/html');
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
})();
