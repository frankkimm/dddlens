// Removes the Git repositories of the probe workspaces after all probes. Git writes its objects read-only; left
// behind they make mvn clean fail on Windows, also when a probe server was stopped without its own clean-up.
import { chmodSync, existsSync, readdirSync, rmSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const target = resolve(dirname(fileURLToPath(import.meta.url)), '../../../../target');

export default function teardown() {
  for (const folder of ['e2e-edit', 'e2e-history'].map((name) => join(target, name, '.git'))) {
    if (!existsSync(folder)) {
      continue;
    }
    for (const entry of readdirSync(folder, { recursive: true, withFileTypes: true })) {
      if (entry.isFile()) {
        chmodSync(join(entry.parentPath, entry.name), 0o666);
      }
    }
    rmSync(folder, { recursive: true, force: true });
  }
}
