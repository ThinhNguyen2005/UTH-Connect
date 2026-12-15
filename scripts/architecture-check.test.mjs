import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, rmSync, writeFileSync } from 'node:fs';
import os from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { checkArchitecture, repoRoot } from './architecture-check.mjs';

test('architecture-check passes on current UTH-Connect repository', () => {
  const { errors } = checkArchitecture(repoRoot);
  assert.deepEqual(errors, []);
});

test('architecture-check detects domain Compose import, ViewModel Context, and hardcoded dp literal', (t) => {
  const dir = mkdtempSync(join(os.tmpdir(), 'uth-arch-check-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  const pkg = join(dir, 'app/src/main/java/com/giathinh/uthconnect');
  mkdirSync(join(pkg, 'domain/model'), { recursive: true });
  mkdirSync(join(pkg, 'presentation/demo'), { recursive: true });
  mkdirSync(join(dir, 'docs/web'), { recursive: true });

  writeFileSync(join(pkg, 'domain/model/Demo.kt'), 'package x\nimport androidx.compose.runtime.Immutable\n');
  writeFileSync(join(pkg, 'presentation/demo/DemoViewModel.kt'), 'package x\nimport android.content.Context\n');
  writeFileSync(join(pkg, 'presentation/demo/DemoCard.kt'), 'package x\nval w = 12.dp\n');
  for (const doc of [
    'docs/CODING_STANDARDS.md',
    'docs/Design.md',
    'docs/Design-system.md',
    'docs/UI-UX.md',
    'docs/web/ANTI_AI_DESIGN_SYSTEM.md',
  ]) {
    writeFileSync(join(dir, doc), '# Doc\nHomeEventCardWidth HomeHousingCardWidth HomeBookCardWidth HomeLostFoundCardWidth\n');
  }

  const { errors } = checkArchitecture(dir);
  assert.ok(errors.some((e) => e.includes('Android domain boundary')));
  assert.ok(errors.some((e) => e.includes('Android ViewModel boundary')));
  assert.ok(errors.some((e) => e.includes('Android design token')));
});
