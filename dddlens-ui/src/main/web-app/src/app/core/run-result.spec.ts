import { describe, expect, it } from 'vitest';
import type { FullRun } from './api/types';
import { runResultKey } from './run-result';

type Summary = Pick<FullRun, 'result' | 'applications' | 'system'>;

const step = (result: string | null, context = false) => ({ result, context }) as FullRun['applications'][number];

describe('runResultKey', () => {
  it('names a failed overview when every application is done', () => {
    const run = { result: 'failed', applications: [step('success')], system: { result: 'failed', message: 'boom' } };
    expect(runResultKey(run as Summary)).toBe('runEndedSystemFailed');
  });

  it('names failed applications first, also when the overview failed too', () => {
    const run = { result: 'failed', applications: [step('failed')], system: { result: 'failed', message: 'boom' } };
    expect(runResultKey(run as Summary)).toBe('runEndedFailed');
  });

  it('keeps done and cancelled', () => {
    expect(runResultKey({ result: 'success', applications: [], system: null } as Summary)).toBe('runSucceeded');
    expect(runResultKey({ result: 'cancelled', applications: [], system: null } as Summary)).toBe('runCancelled');
  });
});
