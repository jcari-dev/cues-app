// Records what a real Cues server answers about its demo accounts into recorded.js, which the console
// preview replays. Run it again after changing the server, on a fresh one started with CUES_DEMO=true. It
// edits the sample steps in the database to show what that looks like, so never run it on one in use:
//   COMPOSE_PROJECT_NAME=cues-record node --env-file=.env site/record.mjs
import { execSync } from 'node:child_process';
import { writeFileSync } from 'node:fs';

const { CUES_URL = 'http://localhost:8080', CUES_ADMIN_USER = 'admin', CUES_ADMIN_PASSWORD } = process.env;
const authorization = `Basic ${btoa(`${CUES_ADMIN_USER}:${CUES_ADMIN_PASSWORD}`)}`;

async function get(path) {
  const response = await fetch(`${CUES_URL}/api/support/${path}?tz=UTC`, { headers: { authorization } });
  if (!response.ok) throw new Error(`${path} answered ${response.status}`);
  return response.text();
}

if (!process.env.COMPOSE_PROJECT_NAME) throw new Error('Set COMPOSE_PROJECT_NAME to the throwaway stack that CUES_URL points at.');
const recorded = {
  day: new Date().toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric', timeZone: 'UTC' }),
};
async function record(prefix, accounts) {
  for (const account of accounts) {
    recorded[`${prefix}accounts/${account}/record`] = await get(`accounts/${account}/record`);
    const trail = JSON.parse(await get(`accounts/${account}/trail`));
    if (trail.chain.intact === Boolean(prefix)) throw new Error(`${account} is not as expected. Start from a fresh stack.`);
    recorded[`${prefix}accounts/${account}/trail`] = trail;
  }
}
const ends = ['demo-4812', 'demo-7350', 'demo-3377'];
await record('', [...ends, 'demo-2291']);
execSync('docker compose exec -T db psql -U cues -d cues', { input: "update steps set label = 'Keep my plan' where account like 'demo-%' and seq = 2;" });
await record('edited/', ends);
writeFileSync(new URL('recorded.js', import.meta.url), `window.recorded = ${JSON.stringify(recorded, null, 1)};\n`);
