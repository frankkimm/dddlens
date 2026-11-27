import { Injectable, NgZone, inject, signal } from '@angular/core';
import { ApiService, problemOf } from './api/api.service';
import type { FullRun, RunStep } from './api/types';
import { I18n } from './i18n';

/** The steps of an application in a full run, in their order. */
const ORDER = ['WAITING', 'START', 'BUILD', 'RESOLUTION', 'ANALYSIS', 'OUTPUT', 'CONTEXT', 'DONE'];

/** End of a run as the server reports it. */
interface RunFinished {
  kind: string;
  application: string;
  result: 'success' | 'failed';
  stage?: string | null;
  message?: string | null;
  errors?: number;
  warnings?: number;
  millis?: number;
}

/** The message in the status line: what happened last, with a retry for a failed quick run. */
export interface StatusMessage {
  kind: 'info' | 'ok' | 'error';
  text: string;
  /** application whose quick run failed and can be started again */
  retry?: string;
}

/**
 * Follows the runs of the server (events) and tells the views when to load again: after every quick run, so that
 * all views show the new state. Keeps which applications have a saved correction that is not taken over yet.
 *
 * The stream of events is open only while this tab waits for a run: a browser allows six connections to one
 * address, and a stream that every open tab kept would leave later tabs without any.
 */
@Injectable({ providedIn: 'root' })
export class Runs {
  private readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly zone = inject(NgZone);

  /** Counts finished runs; views that read it load again after each one. */
  readonly changed = signal(0);
  /** Applications with a saved correction whose quick run has not ended yet. */
  readonly pending = signal<ReadonlySet<string>>(new Set());
  /** The last message for the status line. */
  readonly message = signal<StatusMessage | undefined>(undefined);
  /** The full run this tab follows: running or ended last. */
  readonly full = signal<FullRun | undefined>(undefined);

  private source?: EventSource;
  private timer?: ReturnType<typeof setTimeout>;

  /** Waits for the quick run of an application: opens the stream of events before the change is sent. */
  expect(app: string): void {
    this.pending.update((apps) => new Set([...apps, app]));
    this.open();
  }

  /** Stops waiting for an application, e.g. when saving failed. */
  forget(app: string): void {
    this.remove(app);
  }

  /** Notes a saved correction: the quick run of its application follows. */
  saved(app: string, file: string): void {
    this.message.set({ kind: 'info', text: this.i18n.t('savedIn')
      .replace('{file}', file).replace('{app}', app) });
  }

  /** Starts the quick run of an application again, e.g. after it failed. */
  retry(app: string): void {
    this.expect(app);
    this.message.set({ kind: 'info', text: this.i18n.t('quickRunning').replace('{app}', app) });
    this.api.quickRun(app).catch((error: unknown) => {
      this.forget(app);
      this.message.set({ kind: 'error', text: problemOf(error).detail, retry: app });
    });
  }

  /** Follows a full run: opens the stream of events until it ends. */
  follow(run: FullRun): void {
    this.full.set(run);
    if (run.running) {
      this.open(60 * 60_000);
    }
  }

  /** Looks for a full run started before this page was loaded, e.g. in another tab. */
  resume(): void {
    this.api.currentRun().then((run) => {
      if (run) {
        this.follow(run);
      }
    }, () => undefined);
  }

  /** Clears the status line. */
  dismiss(): void {
    this.message.set(undefined);
  }

  private open(limit = 120_000): void {
    clearTimeout(this.timer);
    // a run that ends without event (e.g. the server stopped) must not keep the stream open forever
    this.timer = setTimeout(() => this.zone.run(() => {
      this.pending.set(new Set());
      this.close();
      this.changed.update((count) => count + 1);
    }), limit);
    if (this.source || typeof EventSource === 'undefined') {
      return;
    }
    this.source = new EventSource('api/events');
    // events sent before the stream was open are lost: take the state of the followed run once it is open
    this.source.addEventListener('open', () => this.catchUp());
    this.source.addEventListener('run.finished', (event) => {
      const data = JSON.parse((event as MessageEvent<string>).data) as RunFinished | FullRun;
      this.zone.run(() => 'applications' in data ? this.fullFinished(data) : this.finished(data));
    });
    this.source.addEventListener('run.stage', (event) => {
      const data = JSON.parse((event as MessageEvent<string>).data) as RunStep | { kind: string };
      if ('run' in data) {
        this.zone.run(() => this.step(data));
      }
    });
    // the applications are done; the outputs are being recorded as a commit
    this.source.addEventListener('run.recording', (event) => {
      const data = JSON.parse((event as MessageEvent<string>).data) as FullRun;
      this.zone.run(() => {
        const run = this.full();
        if (run && run.id === data.id) {
          this.full.set({ ...run, recording: true });
        }
      });
    });
  }

  private catchUp(): void {
    const followed = this.full();
    if (!followed?.running) {
      return;
    }
    this.api.currentRun().then((run) => this.zone.run(() => {
      if (run && run.id === followed.id) {
        if (run.running) {
          // an event may have arrived before this answer: per application the further step wins
          const known = this.full();
          const ahead = (step: RunStep) => known?.applications.find((other) => other.application === step.application
            && ORDER.indexOf(other.step) > ORDER.indexOf(step.step));
          this.full.set({ ...run, applications: run.applications.map((step) => ahead(step) ?? step) });
        } else {
          this.fullFinished(run);
        }
      }
    }), () => undefined);
  }

  private step(step: RunStep): void {
    const run = this.full();
    if (!run || run.id !== step.run) {
      return;
    }
    const applications = run.applications.some((known) => known.application === step.application)
      ? run.applications.map((known) => known.application === step.application ? step : known)
      : [...run.applications, step];
    this.full.set({ ...run, applications });
  }

  private fullFinished(run: FullRun): void {
    const followed = this.full();
    if (followed && followed.id !== run.id) {
      return;
    }
    this.full.set(run);
    if (this.pending().size === 0) {
      this.close();
    }
    this.changed.update((count) => count + 1);
  }

  private close(): void {
    clearTimeout(this.timer);
    this.source?.close();
    this.source = undefined;
  }

  private remove(app: string): void {
    this.pending.update((apps) => {
      const rest = new Set(apps);
      rest.delete(app);
      return rest;
    });
    if (this.pending().size === 0 && !this.full()?.running) {
      this.close();
    }
  }

  private finished(data: RunFinished): void {
    if (!this.pending().has(data.application)) {
      return;
    }
    this.remove(data.application);
    if (data.result === 'success') {
      const seconds = ((data.millis ?? 0) / 1000).toLocaleString(this.i18n.language(), { maximumFractionDigits: 1 });
      this.message.set({ kind: 'ok', text: this.i18n.t('quickDone').replace('{app}', data.application)
        .replace('{seconds}', seconds) });
    } else {
      this.message.set({ kind: 'error', text: this.i18n.t('quickFailed').replace('{app}', data.application)
        + ' ' + (data.message ?? ''), retry: data.application });
    }
    this.changed.update((count) => count + 1);
  }
}
