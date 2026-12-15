import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { FullRun } from '../core/api/types';
import { runResultKey } from '../core/run-result';
import { I18n } from '../core/i18n';
import { Page } from '../core/page';
import { Runs } from '../core/runs';
import { WhenPipe } from '../ui/format';
import { RunPanelState } from '../ui/run-panel';
import { RunSteps } from '../ui/run-steps';

/**
 * A full run with an address of its own: the progress of every application step by step, the result and the
 * commit. The server knows the last run since its start; older states are in the history.
 */
@Component({
  selector: 'dl-run',
  imports: [RouterLink, RunSteps, WhenPipe],
  template: `
    @if (run(); as r) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('fullRun') }}</h1>
          <p class="sub">{{ r.started | when }}@if (r.finished) { – {{ r.finished | when }} } ·
            {{ r.running ? i18n.t('runRunning') : i18n.t(resultKey(r)) }}@if (!r.build) { · {{ i18n.t(r.source === 'sources' ? 'fromSources' : 'withoutBuild') }} }</p>
        </section>
        <section class="card" aria-live="polite">
          <dl-run-steps [run]="r" />
          @if (r.problem) { <p class="note error" role="alert">{{ r.problem }}</p> }
          @if (r.system?.result === 'failed') {
            <p class="note error system-failed" role="alert">{{ i18n.t('runSystemFailed') }} <code>{{ r.system?.message }}</code></p>
          }
          @if (r.running && r.recording) { <p class="note info" role="status">{{ i18n.t('runRecording') }}</p> }
          @if (r.recorded; as rec) {
            @if (rec.committed) {
              <p class="note ok">{{ i18n.t('recorded') }} <code>{{ (rec.commit ?? '').substring(0, 7) }}</code> · {{ rec.message }}</p>
            }
          }
          <div class="actions">
            @if (r.running && !r.recording) {
              <button class="btn" type="button" (click)="cancel(r.id)">{{ i18n.t('cancel') }}</button>
            } @else if (!r.running) {
              <button class="btn primary" type="button" (click)="panel.show()">{{ i18n.t('newRun') }}</button>
              <a class="btn" routerLink="/history">{{ i18n.t('history') }}</a>
            }
          </div>
        </section>
      </div>
    } @else if (missing()) {
      <section class="card empty"><h1 class="title">{{ i18n.t('fullRun') }}</h1>
        <p class="sub">{{ i18n.t('runUnknown') }}</p>
        <a class="btn" routerLink="/history">{{ i18n.t('history') }}</a></section>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .actions { display: flex; gap: 8px; margin-top: 12px; }
    .empty { text-align: center; padding: 32px 16px; }`,
})
export class RunView {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);
  protected readonly panel = inject(RunPanelState);
  private readonly loaded = signal<FullRun | null | undefined>(undefined);
  /** The run of this address: the followed one while it is the same, otherwise as the server knows it. */
  protected readonly run = computed(() => {
    const followed = this.runs.full();
    if (followed && followed.id === this.id()) {
      return followed;
    }
    const loaded = this.loaded();
    return loaded && loaded.id === this.id() ? loaded : undefined;
  });
  protected readonly missing = computed(() => this.loaded() === null || (this.loaded() !== undefined && !this.run()));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('fullRun'), link: ['/runs', this.id()] }], 'helpRun'));
    effect(() => {
      const id = this.id();
      this.api.currentRun().then((run) => {
        this.loaded.set(run && run.id === id ? run : null);
        if (run && run.id === id && run.running) {
          this.runs.follow(run);
        }
      }, () => this.loaded.set(null));
    });
  }

  protected cancel(id: string): void {
    void this.api.cancelRun(id);
  }

  protected readonly resultKey = runResultKey;
}
