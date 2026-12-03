'use strict';

// Fails if the script grows past its size budget, measured gzipped as browsers download it.
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const BUDGET_BYTES = 6 * 1024;
const file = path.join(__dirname, '..', 'src', 'cues.js');
const source = fs.readFileSync(file);
const gzipped = zlib.gzipSync(source, { level: 9 }).length;

console.log(`cues.js: ${source.length} bytes, ${gzipped} bytes gzipped (budget ${BUDGET_BYTES})`);
if (gzipped > BUDGET_BYTES) {
  console.error('cues.js is over its size budget.');
  process.exit(1);
}
