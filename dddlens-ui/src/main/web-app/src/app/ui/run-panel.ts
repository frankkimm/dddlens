import { A11yModule } from '@angular/cdk/a11y';
import { Component, HostListener, Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { RecordResult, SettingsView, StatusView } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { Runs } from '../core/runs';
import { RouterLink } from '@angular/router';
import { CliCommand, argument } from './cli-command';
import { RunSteps } from './run-steps';

/** How a full run reads the applications: with build, without build from the classes, from the sources. */
type RunWay = 'build' | 'classes' | 'sources';

/** Opens the panel for full runs, optionally with some applications chosen. */
@Injectable({ providedIn: 'root' })
export class RunPanelState {
  readonly open = signal(false);
  readonly preselected = signal<string[]>([]);
  private opener?: HTMLElement | null;

  show(applications: string[] = []): void {
    this.opener = document.activeElement as HTMLElement | null;
    this.preselected.set(applications);
    this.open.set(true);
  }

  close(): void {
    this.open.set(false);
    setTimeout(() => this.opener?.focus(), 0);
  }
}

const REASONS: Record<string, TextKey> = {
  NO_REPOSITORY: 'noRecordRepository', OPERATION_IN_PROGRESS: 'noRecordOperation', NO_IDENTITY: 'noRecordIdentity',
  RUN_FAILED: 'noRecordFailed', NOTHING_CHANGED: 'noRecordNothing', REJECTED: 'noRecordRejected', OFF: 'noRecordOff',
};

/**
 * The panel for full runs: which applications, whether to record the outputs as a commit, then the progress of each
 * application step by step, cancelling, and the result with the commit.
 */
@Component({
  selector: 'dl-run-panel',
  imports: [A11yModule, RouterLink, RunSteps, CliCommand],
  template: `
    @if (state.open()) {
      <div class="backdrop" (click)="state.close()" aria-hidden="true"></div>
      <aside class="panel" role="dialog" aria-modal="true" aria-labelledby="run-title" cdkTrapFocus
        [cdkTrapFocusAutoCapture]="true">
        <header class="panel-head">
          <h2 id="run-title">{{ i18n.t('fullRun') }}</h2>
          <button class="btn small" type="button" (click)="state.close()">{{ i18n.t('close') }}</button>
        </header>
        @if (run(); as r) {
          <section aria-live="polite">
            <p class="sub">{{ r.running ? i18n.t('runRunning') : resultText(r.result) }}</p>
            <dl-run-steps [run]="r" />
            <p class="page-link"><a [routerLink]="['/runs', r.id]" (click)="state.close()">{{ i18n.t('runAsPage') }}</a></p>
            @if (r.problem) { <p class="note error" role="alert">{{ r.problem }}</p> }
            @if (r.running && r.recording) {
              <p class="note info">{{ i18n.t('runRecording') }}</p>
            } @else if (r.running) {
              <div class="actions">
                <button class="btn" type="button" [disabled]="cancelling()" (click)="cancel(r.id)">{{ i18n.t('cancel') }}</button>
              </div>
            } @else {
              @if (recorded(); as rec) {
                @if (rec.committed) {
                  <p class="note ok">{{ i18n.t('recorded') }} <code>{{ (rec.commit ?? '').substring(0, 7) }}</code> · {{ rec.message }}
                    <small class="sub">{{ rec.files.length }} {{ i18n.t('files') }}</small></p>
                } @else if (rec.reason) {
                  <p class="note warn">{{ reasonText(rec.reason) }} @if (rec.detail) { <small class="sub">{{ rec.detail }}</small> }</p>
                }
              }
              <div class="actions">
                @if (r.result === 'success' && !recorded()?.committed) {
                  <button class="btn" type="button" (click)="record(r)">{{ i18n.t('recordState') }}</button>
                }
                <button class="btn primary" type="button" (click)="again()">{{ i18n.t('newRun') }}</button>
              </div>
            }
          </section>
        } @else if (status(); as s) {
          <fieldset class="apps">
            <legend>{{ i18n.t('applications') }}</legend>
            @for (card of s.applications; track card.ref.id) {
              <label><input type="checkbox" [checked]="chosen().has(card.ref.id)" (change)="toggle(card.ref.id)"> {{ card.ref.label }}</label>
            }
          </fieldset>
          <fieldset class="apps">
            <legend>{{ i18n.t('runWay') }}</legend>
            @for (option of ways; track option.way) {
              <label><input type="radio" name="run-way" [checked]="way() === option.way" (change)="way.set(option.way)"> {{ i18n.t(option.label) }}</label>
            }
            <p class="sub">{{ i18n.t(wayNote()) }}</p>
          </fieldset>
          <label class="check"><input type="checkbox" [checked]="images()" (change)="images.set(!images())"> {{ i18n.t('renderImages') }}</label>
          @if (!images()) { <p class="sub">{{ i18n.t('renderImagesNote') }}</p> }
          <label class="check"><input type="checkbox" [checked]="current()" (change)="current.set(!current())"> {{ i18n.t('runCurrent') }}</label>
          <label class="check"><input type="checkbox" [checked]="recordAfter()" [disabled]="!!settings()?.blocked"
            (change)="recordAfter.set(!recordAfter())"> {{ i18n.t('recordAfter') }}</label>
          @if (settings()?.blocked; as blocked) { <p class="sub">{{ reasonText(blocked) }}</p> }
          <label for="run-message">{{ i18n.t('commitText') }}</label>
          <input id="run-message" class="field" [value]="message()" (input)="message.set($any($event.target).value)">
          <p class="sub">{{ i18n.t('fullRunNote') }}</p>
          @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          <div class="actions">
            <button class="btn primary" type="button" [disabled]="chosen().size === 0 || starting()" (click)="start(s)">{{ i18n.t('startRun') }}</button>
          </div>
          @if (chosen().size > 0) { <dl-cli-command [command]="command(s.applications.length)" /> }
        }
      </aside>
    }`,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, .25); z-index: 20; }
    .panel { position: fixed; top: 0; right: 0; bottom: 0; width: min(560px, 100vw); background: var(--surface);
      border-left: 1px solid var(--line); z-index: 21; overflow-y: auto; padding: 16px 18px; display: flex;
      flex-direction: column; gap: 12px; }
    .panel-head { display: flex; justify-content: space-between; gap: 8px; align-items: flex-start; }
    .panel-head h2 { font-size: 16px; margin: 0; }
    .apps { border: 1px solid var(--line); border-radius: var(--radius-box); padding: 8px 12px; display: flex;
      flex-direction: column; gap: 6px; }
    .check { display: flex; gap: 6px; align-items: center; }
    .page-link { font-size: 13px; }
    .actions { display: flex; gap: 8px; margin-top: 8px; }`,
})
export class RunPanel {
  protected readonly i18n = inject(I18n);
  protected readonly state = inject(RunPanelState);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);

  protected readonly status = signal<StatusView | undefined>(undefined);
  protected readonly settings = signal<SettingsView | undefined>(undefined);
  protected readonly chosen = signal<ReadonlySet<string>>(new Set());
  protected readonly recordAfter = signal(true);
  /** The ways of a run: with build, without build from the classes, from the sources. */
  protected readonly ways: { way: RunWay; label: TextKey }[] = [
    { way: 'build', label: 'runWayBuild' }, { way: 'classes', label: 'runWayClasses' },
    { way: 'sources', label: 'runWaySources' }];
  protected readonly way = signal<RunWay>('build');
  protected readonly wayNote = computed<TextKey>(() => this.way() === 'build' ? 'runWayBuildNote'
    : this.way() === 'classes' ? 'runWayClassesNote' : 'runWaySourcesNote');
  /** What a run without build analyses; null with build. */
  private readonly source = computed(() => { const way = this.way(); return way === 'build' ? null : way; });

  /** The same run as a command of the command line; recording has no option there. */
  protected command(applications: number): string {
    const chosen = this.chosen().size === applications ? []
      : [...this.chosen()].map((name) => ` -a ${argument(name)}`);
    const way = { build: '', classes: ' --no-build', sources: ' --source sources' }[this.way()];
    return `dddlens run {workspace}${chosen.join('')}${way}${this.current() ? ' --current' : ''}`;
  }
  /** Analyse what the project directories have checked out, also where the workspace file fixes a state. */
  protected readonly current = signal(false);
  /** Render the images; without them the images of the last run with images stay. */
  protected readonly images = signal(true);
  protected readonly message = signal('');
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly starting = signal(false);
  protected readonly cancelling = signal(false);
  private readonly manual = signal<RecordResult | undefined>(undefined);
  private readonly fresh = signal(false);

  /** The run this panel shows: the followed one unless the user asked for a new one. */
  protected readonly run = computed(() => this.fresh() ? undefined : this.runs.full());
  protected readonly recorded = computed(() => this.manual() ?? this.run()?.recorded ?? undefined);

  constructor() {
    effect(() => {
      if (this.state.open()) {
        untracked(() => this.load());
      }
    });
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.state.open()) {
      this.state.close();
    }
  }

  protected toggle(application: string): void {
    const next = new Set(this.chosen());
    if (next.has(application)) {
      next.delete(application);
    } else {
      next.add(application);
    }
    this.chosen.set(next);
  }

  protected start(status: StatusView): void {
    this.starting.set(true);
    this.problem.set(undefined);
    const all = this.chosen().size === status.applications.length;
    this.api.startRun(all ? [] : [...this.chosen()], this.recordAfter() && !this.settings()?.blocked,
      this.message() || null, this.way() === 'build', this.source(), this.current(), this.images()).then((run) => {
      this.starting.set(false);
      this.fresh.set(false);
      this.manual.set(undefined);
      this.runs.follow(run);
    }, (error: unknown) => {
      this.starting.set(false);
      const problem = problemOf(error);
      this.problem.set(problem.status === 409 ? this.i18n.t('runActive') : problem.detail);
    });
  }

  protected cancel(id: string): void {
    this.cancelling.set(true);
    this.api.cancelRun(id).finally(() => this.cancelling.set(false));
  }

  protected record(run: { applications: { application: string; context: boolean }[] }): void {
    // applications only read for the calls between them were not run: they are not part of the recorded state
    this.api.recordState(run.applications.filter((step) => !step.context).map((step) => step.application),
      this.message() || null)
      .then((result) => this.manual.set(result), (error: unknown) => this.problem.set(problemOf(error).detail));
  }

  protected again(): void {
    this.fresh.set(true);
    this.manual.set(undefined);
    this.load();
  }

  protected resultText(result: string | null | undefined): string {
    return result === 'success' ? this.i18n.t('runSucceeded') : result === 'cancelled' ? this.i18n.t('runCancelled')
      : this.i18n.t('runEndedFailed');
  }

  protected reasonText(reason: string): string {
    return REASONS[reason] ? this.i18n.t(REASONS[reason]) : reason;
  }

  private load(): void {
    this.api.status().then((status) => {
      this.status.set(status);
      const preselected = this.state.preselected();
      this.chosen.set(new Set(preselected.length > 0 ? preselected
        : status.applications.map((card) => card.ref.id)));
    });
    this.api.settings().then((settings) => {
      this.settings.set(settings);
      this.recordAfter.set(settings.recording && !settings.blocked);
    }, () => this.settings.set(undefined));
    if (!this.runs.full()) {
      this.runs.resume();
    }
  }
}
