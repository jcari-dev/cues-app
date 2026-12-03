// Records what a real Cues server answers about its demo accounts into recorded.js, which the console
// preview replays. Run it again after changing the server, against one started with CUES_DEMO=true:
//   CUES_URL=http://localhost:8080 node --env-file=.env site/record.mjs
import { writeFileSync } from 'node:fs';

const { CUES_URL = 'http://localhost:8080', CUES_ADMIN_USER = 'admin', CUES_ADMIN_PASSWORD } = process.env;
const authorization = `Basic ${btoa(`${CUES_ADMIN_USER}:${CUES_ADMIN_PASSWORD}`)}`;

async function get(path) {
  const response = await fetch(`${CUES_URL}/api/support/${path}?tz=${Intl.DateTimeFormat().resolvedOptions().timeZone}`, { headers: { authorization } });
  if (!response.ok) throw new Error(`${path} answered ${response.status}`);
  return response.text();
}

const recorded = {};
for (const account of ['demo-4812', 'demo-2291', 'demo-7350', 'demo-3377']) {
  recorded[`accounts/${account}/record`] = await get(`accounts/${account}/record`);
  recorded[`accounts/${account}/trail`] = JSON.parse(await get(`accounts/${account}/trail`));
}
for (const path of ['alerts', 'recent']) recorded[path] = JSON.parse(await get(path));
writeFileSync(new URL('recorded.js', import.meta.url), `window.recorded = ${JSON.stringify(recorded, null, 1)};\n`);
