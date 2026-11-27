// Compares the licenses of third-party lists (license-maven-plugin) with the allowed licenses.
// Usage: node scripts/check-licenses.js <allowed-licenses.txt> <license-merges.txt> <THIRD-PARTY.txt>...
'use strict';
const fs = require('fs');

const lines = (file) => fs.readFileSync(file, 'utf8').split(/\r?\n/).filter((line) => line.trim() && !line.startsWith('#'));
const [allowedFile, mergesFile, ...lists] = process.argv.slice(2);
const allowed = new Set(lines(allowedFile).map((line) => line.trim()));
const merges = lines(mergesFile).map((line) => {
  const [canonical, ...patterns] = line.split('|');
  return { canonical, patterns: patterns.map((pattern) => new RegExp(`^(?:${pattern})$`, 'i')) };
});
const canonical = (name) => merges.find((merge) => merge.patterns.some((pattern) => pattern.test(name)))?.canonical ?? name;

/** The content of the balanced parenthesis at the start, or null. */
function leadingGroup(text) {
  if (!text.startsWith('(')) {
    return null;
  }
  let depth = 0;
  for (let i = 0; i < text.length; i++) {
    depth += text[i] === '(' ? 1 : text[i] === ')' ? -1 : 0;
    if (depth === 0) {
      return text.slice(1, i);
    }
  }
  return null;
}

let entries = 0;
const refused = [];
for (const list of lists) {
  if (!fs.existsSync(list)) {
    console.error(`missing ${list}`);
    process.exit(1);
  }
  for (const raw of fs.readFileSync(list, 'utf8').split(/\r?\n/)) {
    let rest = raw.trim();
    if (!rest.startsWith('(')) {
      continue;
    }
    entries++;
    // "(License) (License) Name (group:artifact:version - url)": the leading groups are the licenses; a license may
    // contain parentheses itself, e.g. "(The MIT License (MIT))"
    const licenses = [];
    for (;;) {
      const group = leadingGroup(rest);
      if (group === null || rest.slice(group.length + 2).trim() === '') {
        break;
      }
      licenses.push(group.trim());
      rest = rest.slice(group.length + 2).trim();
    }
    if (!licenses.some((license) => allowed.has(canonical(license)))) {
      refused.push(`${licenses.join(' / ') || 'no license'} – ${rest} (${list})`);
    }
  }
}
if (refused.length > 0) {
  console.log(refused.map((line) => `not allowed: ${line}`).join('\n'));
  console.error('Licenses outside allowed-licenses.txt found.');
  process.exit(1);
}
console.log(`All licenses of ${entries} library entries allowed.`);
