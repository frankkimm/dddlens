import { Signal, computed, effect, inject, signal, untracked } from '@angular/core';
import { problemOf } from './api/api.service';
import type { Problem } from './api/types';
import { Runs } from './runs';
import { ViewState } from './view-state';

/** State of a loaded view. */
export interface Loaded<T> {
  readonly value: Signal<T | undefined>;
  readonly problem: Signal<Problem | undefined>;
  readonly loading: Signal<boolean>;
  reload(): void;
}

/**
 * Loads a value whenever the key changes, e.g. the parameters of the address, and again after every quick run, so
 * that a correction shows everywhere, and when the compared states change; keeps the last answer only. Must be
 * called in an injection context.
 */
export function load<K, T>(key: () => K, fetch: (key: K) => Promise<T>): Loaded<T> {
  const value = signal<T | undefined>(undefined);
  const problem = signal<Problem | undefined>(undefined);
  const loading = signal(true);
  const version = signal(0);
  const runs = inject(Runs);
  const states = inject(ViewState);
  let latest = 0;
  effect(() => {
    version();
    runs.changed();
    states.from();
    states.to();
    const current = key();
    const call = ++latest;
    untracked(() => {
      loading.set(true);
      fetch(current).then(
        (result) => {
          if (call === latest) {
            value.set(result);
            problem.set(undefined);
            loading.set(false);
          }
        },
        (error: unknown) => {
          if (call === latest) {
            value.set(undefined);
            problem.set(problemOf(error));
            loading.set(false);
          }
        },
      );
    });
  });
  return {
    value: computed(() => value()),
    problem: computed(() => problem()),
    loading: computed(() => loading()),
    reload: () => version.update((v) => v + 1),
  };
}
