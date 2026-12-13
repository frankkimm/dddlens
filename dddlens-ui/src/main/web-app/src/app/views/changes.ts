import { Component, effect, inject, input, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { PendingChanges, RecordResult } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { Runs } from '../core/runs';
import { Excerpt } from '../ui/excerpt';
import { ProblemNote } from '../ui/problem-note';
import { RunPanelState } from '../ui/run-panel';

/**
 * Changes of the configuration of an application that are not committed yet: the difference to the last commit,
 * with a full run to take them over or discarding them.
 */
@Component({
  selector: 'dl-changes',
  imports: [Excerpt, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('pendingChanges') }}</h1>
          <p class="sub mono">{{ v.file }}</p>
          @if (v.repository) { <p class="sub">{{ i18n.t('repository') }}: <code>{{ v.repository }}</code></p> }
        </section>
        <section class="card">
          @if (!v.repository) {
            <p class="sub">{{ i18n.t('noRepositoryForConfig') }}</p>
          } @else if (v.changed) {
            <dl-excerpt [lines]="v.excerpt" />
            <div class="actions">
              <button class="btn primary" type="button" (click)="fullRun()">{{ i18n.t('fullRun') }} …</button>
              @if (confirming()) {
                <span class="sub">{{ i18n.t('discardConfirm') }}</span>
                <button class="btn" type="button" (click)="discard(v)">{{ i18n.t('discard') }}</button>
                <button class="btn" type="button" (click)="confirming.set(false)">{{ i18n.t('cancel') }}</button>
              } @else {
                <button class="btn" type="button" (click)="confirming.set(true)">{{ i18n.t('discard') }} …</button>
              }
              <button class="btn" type="button" [attr.aria-expanded]="committing()" (click)="committing.set(!committing())">{{ i18n.t('commitChanges') }} …</button>
            </div>
            @if (committing()) {
              <div class="commit">
                <label for="commit-message">{{ i18n.t('commitText') }}</label>
                <input id="commit-message" class="field" [value]="message()" (input)="message.set($any($event.target).value)">
                <p class="sub">{{ i18n.t('commitChangesNote') }}</p>
                <div class="actions">
                  <button class="btn primary" type="button" (click)="commit(v)">{{ i18n.t('commitChanges') }}</button>
                  <button class="btn" type="button" (click)="committing.set(false)">{{ i18n.t('cancel') }}</button>
                </div>
              </div>
            }
            @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          } @else {
            <p class="sub">{{ i18n.t('noPendingChanges') }}</p>
          }
          @if (committed(); as c) {
            <p class="note ok" role="status">{{ i18n.t('committedChanges') }} <code>{{ (c.commit ?? '').substring(0, 7) }}</code> · {{ c.message }}</p>
          }
        </section>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; margin-top: 8px; }
    .commit { display: flex; flex-direction: column; gap: 6px; margin-top: 12px; }`,
})
export class ChangesPage {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);
  private readonly panel = inject(RunPanelState);
  protected readonly view = load(() => this.app(), (app) => this.api.pendingChanges(app));
  protected readonly confirming = signal(false);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly committing = signal(false);
  protected readonly message = signal('');
  protected readonly committed = signal<RecordResult | undefined>(undefined);

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('pendingChanges'), link: ['/app', this.app(), 'changes'] }], 'helpChanges'));
  }

  protected fullRun(): void {
    this.panel.show([this.app()]);
  }

  protected discard(changes: PendingChanges): void {
    this.confirming.set(false);
    this.problem.set(undefined);
    this.runs.expect(this.app());
    this.api.discardChanges(this.app(), changes.fingerprint).then(() => {
      this.runs.saved(this.app(), changes.file);
      this.view.reload();
    }, (error: unknown) => {
      this.runs.forget(this.app());
      const problem = problemOf(error);
      this.problem.set(problem.status === 409 ? this.i18n.t('conflict').replace('{time}', '') : problem.detail);
    });
  }

  /** Commits only the configuration file in its repository; the views keep showing the last run. */
  protected commit(changes: PendingChanges): void {
    this.problem.set(undefined);
    this.committed.set(undefined);
    this.api.commitChanges(this.app(), changes.fingerprint, this.message() || null).then((result) => {
      if (result.committed) {
        this.committing.set(false);
        this.message.set('');
        this.committed.set(result);
        this.view.reload();
      } else {
        this.problem.set(REASONS[result.reason ?? ''] ? this.i18n.t(REASONS[result.reason ?? ''])
          + (result.detail ? ' ' + result.detail : '') : result.reason ?? '');
      }
    }, (error: unknown) => {
      const problem = problemOf(error);
      this.problem.set(problem.status === 409 ? this.i18n.t('conflict').replace('{time}', '') : problem.detail);
    });
  }
}

const REASONS: Record<string, TextKey> = {
  NO_REPOSITORY: 'noRecordRepository', OPERATION_IN_PROGRESS: 'noRecordOperation', NO_IDENTITY: 'noRecordIdentity',
  NOTHING_CHANGED: 'noRecordNothing', REJECTED: 'noRecordRejected',
};
