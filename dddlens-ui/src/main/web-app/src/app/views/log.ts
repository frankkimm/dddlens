import { Component, computed, effect, inject, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { ServerLogView } from '../core/api/types';
import { I18n } from '../core/i18n';
import { Page } from '../core/page';

/**
 * The end of the log of the server, to look into after an error: the last lines, newest at the bottom, with a search
 * that keeps only the lines that match and the lines of a stack trace below them.
 */
@Component({
  selector: 'dl-log',
  template: `
    <section class="card">
      <h1 class="title">{{ i18n.t('serverLog') }}</h1>
      @if (log(); as l) {
        @if (l.file) { <p class="sub">{{ i18n.t('serverLogNote') }} <code>{{ l.file }}</code></p> }
        <div class="tools">
          <label class="visually-hidden" for="log-filter">{{ i18n.t('serverLogFilter') }}</label>
          <input id="log-filter" class="field" type="search" [placeholder]="i18n.t('serverLogFilter')" [value]="filter()"
            (input)="filter.set($any($event.target).value)">
          <button class="btn small" type="button" (click)="load()">{{ i18n.t('serverLogReload') }}</button>
        </div>
        @if (l.lines.length === 0) {
          <p class="sub">{{ i18n.t('serverLogEmpty') }}</p>
        } @else {
          <p class="sub">{{ tailText(l) }}@if (filter()) { · {{ shown().length }} }</p>
          <pre class="log" tabindex="0" [attr.aria-label]="i18n.t('serverLog')"><code>@for (line of shown(); track $index) {<span [class]="kind(line)">{{ line }}</span>
}</code></pre>
        }
      } @else if (problem(); as p) {
        <p class="note error" role="alert">{{ p }}</p>
      } @else {
        <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
      }
    </section>`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .tools { display: flex; gap: 8px; margin: 8px 0; }
    .tools .field { flex: 1; min-width: 0; }
    .log { max-height: 70vh; overflow: auto; font-size: 12px; line-height: 1.45; white-space: pre-wrap;
      overflow-wrap: anywhere; }
    .log .severe { color: var(--del); }
    .log .warning { color: var(--warn, var(--del)); }`,
})
export class LogPage {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly log = signal<ServerLogView | undefined>(undefined);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly filter = signal('');
  /** The lines that match the search, each with the indented lines of a stack trace that follow it. */
  protected readonly shown = computed(() => {
    const lines = this.log()?.lines ?? [];
    const filter = this.filter().trim().toLowerCase();
    if (!filter) {
      return lines;
    }
    const shown: string[] = [];
    let keep = false;
    for (const line of lines) {
      const continued = /^\s/.test(line) || line.startsWith('Caused by');
      keep = continued ? keep : line.toLowerCase().includes(filter);
      if (keep || (continued && line.toLowerCase().includes(filter))) {
        shown.push(line);
      }
    }
    return shown;
  });

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('serverLog'), link: ['/log'] }], 'helpLog'));
    this.load();
  }

  protected load(): void {
    this.api.serverLog().then((log) => {
      this.problem.set(undefined);
      this.log.set(log);
    }, (error: unknown) => this.problem.set(problemOf(error).detail));
  }

  protected tailText(log: ServerLogView): string {
    return this.i18n.t('serverLogTail').replace('{0}', String(Math.min(log.lines.length, log.limit)));
  }

  /** How a line looks: errors and warnings stand out. */
  protected kind(line: string): string {
    return / SEVERE /.test(line) ? 'severe' : / WARNING /.test(line) ? 'warning' : '';
  }
}
