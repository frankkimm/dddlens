import type { TextKey } from './i18n';
import type { FullRun } from './api/types';

/**
 * The text that sums up a finished run: done, cancelled, failed for an application, or failed only for the system
 * overview while every application is done.
 */
export function runResultKey(run: Pick<FullRun, 'result' | 'applications' | 'system'>): TextKey {
  if (run.result === 'success') {
    return 'runSucceeded';
  }
  if (run.result === 'cancelled') {
    return 'runCancelled';
  }
  const applicationFailed = run.applications.some((step) => !step.context && step.result === 'failed');
  return !applicationFailed && run.system?.result === 'failed' ? 'runEndedSystemFailed' : 'runEndedFailed';
}
