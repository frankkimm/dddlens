import { Component, OnDestroy, computed, effect, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { CodeComparison, CodeStates } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { Page, appCrumbs } from '../core/page';
import { CliCommand, argument } from '../ui/cli-command';
import { StatePicker } from '../ui/state-picker';

/** How both states are analysed: with build, without build from the classes, from the sources. */
type Way = 'build' | 'classes' | 'sources';

/** How often the state of a running comparison is asked for. */
const POLL_MILLIS = 1000;

/** The steps of a state in their order. */
const ORDER = ['copy', 'build', 'resolution', 'analysis', 'done'];

/** One line of the list of steps. */
interface StepLine {
  readonly label: TextKey;
  readonly status: 'done' | 'running' | 'open' | 'skipped';
}

/**
 * Compares two states of the code of an application: branch, tag or commit of its project directory. Both are
 * documented in copies of their own; the page shows the steps of each state like a full run and afterwards opens the
 * application in the comparison mode. A comparison going on, or the last one, shows again when the page is opened.
 */
@Component({
  selector: 'dl-compare-states',
  imports: [StatePicker, CliCommand],
  template: `
    <div class="stack">
      <section class="card">
        <h1 class="title">{{ i18n.t('compareStatesTitle') }}</h1>
        <p class="sub">{{ i18n.t('compareStatesIntro') }}</p>
        <form class="form" (submit)="$event.preventDefault(); start()">
          <dl-state-picker [app]="app()" [states]="states()" [loadProblem]="statesProblem()"
            [label]="i18n.t('compareFrom')" [placeholder]="i18n.t('compareFromPlaceholder')" [(value)]="from" />
          <dl-state-picker [app]="app()" [states]="states()" [label]="i18n.t('compareTo')"
            [placeholder]="checkedOut()" [(value)]="to" />
          <details class="more">
            <summary>{{ i18n.t('moreOptions') }}</summary>
            <fieldset class="ways">
              <legend>{{ i18n.t('runWay') }}</legend>
              @for (option of ways; track option.way) {
                <label><input type="radio" name="compare-way" [checked]="way() === option.way" (change)="way.set(option.way)"> {{ i18n.t(option.label) }}</label>
              }
            </fieldset>
          </details>
          <div class="actions">
            <button class="btn primary" type="submit" [disabled]="running() || !from().trim()">{{ i18n.t('compareStart') }}</button>
          </div>
          @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          @if (from().trim()) { <dl-cli-command [command]="command()" /> }
        </form>
      </section>
      @if (comparison(); as c) {
        <section class="card progress" aria-labelledby="progress-title" aria-live="polite">
          <div class="progress-head">
            <h2 id="progress-title" class="h3">{{ c.running ? i18n.t('compareRunning') : i18n.t('compareLast') }}</h2>
            <span class="sub">{{ c.application }} · <code>{{ c.from }}</code> → <code>{{ c.to ?? checkedOut() }}</code>
              · {{ i18n.t('compareSince') }} {{ elapsed() }}</span>
          </div>
          @for (state of c.states; track $index) {
            <div class="state">
              <b class="mono">{{ state.label }}</b>
              @if (state.reused) {
                <p class="sub">✓ {{ i18n.t('compareReused') }}</p>
              } @else {
                <ul class="steps">
                  @for (step of steps(state.step, state.built); track step.label) {
                    <li [class]="step.status"><span class="mark" aria-hidden="true">{{ mark(step.status) }}</span>
                      {{ i18n.t(step.label) }}<span class="visually-hidden">: {{ statusText(step.status) }}</span></li>
                  }
                </ul>
              }
            </div>
          }
          @if (c.states.length > 0) {
            <ul class="steps final">
              <li [class]="compareStatus(c)"><span class="mark" aria-hidden="true">{{ mark(compareStatus(c)) }}</span>
                {{ i18n.t('compareStepCompare') }}<span class="visually-hidden">: {{ statusText(compareStatus(c)) }}</span></li>
            </ul>
          }
          @if (c.running && c.lines.length > 0) {
            <pre class="lines" tabindex="0">{{ c.lines.join('\\n') }}</pre>
          } @else if (c.running && c.line) {
            <small class="sub mono">{{ c.line }}</small>
          }
          @if (!c.running) {
            @if (c.result === 'failed') {
              <p class="note error" role="alert">{{ i18n.t('compareFailed') }} {{ c.problem }}</p>
            } @else if (c.same) {
              <p class="note info">{{ i18n.t('compareSame') }}</p>
            } @else if (c.result === 'success') {
              <p class="note ok" role="status">{{ i18n.t('compareDone') }}
                <button class="btn small primary" type="button" (click)="open(c)">{{ i18n.t('compareOpen') }}</button></p>
            }
          }
        </section>
      }
    </div>`,
  styles: `
    .title { font-size: 20px; margin: 0 0 6px; }
    .form { display: flex; flex-direction: column; gap: 10px; max-width: 520px; }
    .form label { display: flex; flex-direction: column; gap: 4px; }
    .more summary { cursor: pointer; color: var(--accent-text); }
    .more .ways { margin-top: 8px; }
    .ways { border: 1px solid var(--line); border-radius: var(--radius-box); padding: 8px 12px; display: flex;
      flex-direction: column; gap: 6px; }
    .ways label { flex-direction: row; gap: 6px; align-items: center; }
    .actions { display: flex; gap: 8px; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; font-weight: 600; }
    .progress-head { display: flex; flex-direction: column; gap: 4px; margin-bottom: 10px; }
    .state { margin: 8px 0; }
    .steps { list-style: none; margin: 4px 0 0; padding: 0 0 0 4px; display: flex; flex-direction: column; gap: 2px; }
    .final { margin-top: 10px; }
    .mark { display: inline-block; width: 18px; }
    .done .mark { color: var(--new); }
    .running { font-weight: 600; }
    .running .mark { color: var(--accent-text); }
    .open, .skipped { color: var(--muted); }
    .lines { margin: 10px 0 0; padding: 8px 10px; background: var(--code); border-radius: var(--radius-box);
      font-family: var(--mono); font-size: 12px; max-height: 180px; overflow: auto; white-space: pre-wrap; }
    .mono { font-family: var(--mono); }`,
})
export class CompareStatesPage implements OnDestroy {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  protected readonly ways: { way: Way; label: TextKey }[] = [
    { way: 'build', label: 'runWayBuild' }, { way: 'classes', label: 'runWayClasses' },
    { way: 'sources', label: 'runWaySources' }];
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly way = signal<Way>('sources');
  protected readonly states = signal<CodeStates | undefined>(undefined);
  protected readonly statesProblem = signal<string | undefined>(undefined);
  protected readonly comparison = signal<CodeComparison | undefined>(undefined);
  protected readonly running = signal(false);
  protected readonly problem = signal<string | undefined>(undefined);
  private readonly now = signal(Date.now());
  /** Whether the comparison was started on this page; only then the page opens it by itself at the end. */
  private startedHere = false;
  private timer: ReturnType<typeof setTimeout> | undefined;
  private readonly clock = setInterval(() => this.now.set(Date.now()), 1000);

  protected readonly elapsed = computed(() => {
    const c = this.comparison();
    if (!c) {
      return '';
    }
    const end = c.finishedAt ? Date.parse(c.finishedAt) : this.now();
    const seconds = Math.max(0, Math.round((end - Date.parse(c.startedAt)) / 1000));
    return seconds < 60 ? `${seconds} s` : `${Math.floor(seconds / 60)} min ${seconds % 60} s`;
  });

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('compareStatesTitle'), link: ['/app', this.app(), 'compare-states'] }],
      'helpCompareStates'));
    effect(() => {
      const app = this.app();
      this.api.codeStates(app).then((states) => this.states.set(states),
        (error: unknown) => this.statesProblem.set(problemOf(error).detail ?? undefined));
    });
    // a comparison going on, or the last one of this application, shows again
    this.api.currentCodeComparison().then((comparison) => {
      if (!comparison || (!comparison.running && comparison.application !== this.app())) {
        return;
      }
      this.comparison.set(comparison);
      if (comparison.application === this.app()) {
        this.from.set(comparison.from);
        this.to.set(comparison.to ?? '');
      }
      if (comparison.running) {
        this.running.set(true);
        this.follow();
      }
    }, () => undefined);
  }

  /** The same comparison as a command of the command line. */
  protected readonly command = computed(() => {
    const to = this.to().trim();
    const way = { build: '', classes: ' --no-build', sources: ' --source sources' }[this.way()];
    return `dddlens diff --workspace {workspace} --code ${argument(this.app())} --from ${argument(this.from().trim())}`
      + (to ? ` --to ${argument(to)}` : '') + way;
  });

  /** What the newer state is when its field stays empty: the checked out branch or commit. */
  protected checkedOut(): string {
    const states = this.states();
    const name = states ? states.branch ?? states.head.name : this.i18n.t('compareToPlaceholder');
    return states ? this.i18n.t('checkedOutState').replace('{0}', name) : name;
  }

  protected start(): void {
    this.problem.set(undefined);
    this.running.set(true);
    const way = this.way();
    this.api.startCodeComparison(this.app(), this.from().trim(), this.to().trim() || null, way === 'build',
      way === 'build' ? null : way).then((comparison) => {
      this.startedHere = true;
      this.comparison.set(comparison);
      this.follow();
    }, (error: unknown) => {
      const problem = problemOf(error);
      if (problem.status === 409) {
        // another comparison is going on: say so and show it
        this.problem.set(this.i18n.t('compareBusy'));
        this.follow();
        return;
      }
      this.running.set(false);
      this.problem.set(problem.detail);
    });
  }

  /** The steps of a state with their status, after the step it reached. */
  protected steps(reached: string, built: boolean): StepLine[] {
    const at = ORDER.indexOf(reached);
    const status = (step: string): StepLine['status'] => {
      const index = ORDER.indexOf(step);
      return index < at ? 'done' : index === at ? 'running' : 'open';
    };
    const build: StepLine = { label: this.way() === 'build' || built ? 'compareStepBuild' : 'compareStepCompile',
      status: reached === 'done' && !built && this.way() === 'build' ? 'skipped' : status('build') };
    return [{ label: 'compareStepCopy', status: status('copy') }, build,
      { label: 'compareStepResolution', status: status('resolution') },
      { label: 'compareStepAnalysis', status: status('analysis') }];
  }

  protected compareStatus(c: CodeComparison): StepLine['status'] {
    if (!c.running) {
      return c.result === 'success' ? 'done' : 'open';
    }
    return c.comparing ? 'running' : 'open';
  }

  protected mark(status: StepLine['status']): string {
    return { done: '✓', running: '●', open: '○', skipped: '–' }[status];
  }

  protected statusText(status: StepLine['status']): string {
    return this.i18n.t(({ done: 'stepDone', running: 'stepRunning', open: 'stepOpen', skipped: 'stepSkipped' } as const)[status]);
  }

  protected open(c: CodeComparison): void {
    if (c.fromState && c.toState) {
      void this.router.navigate(['/app', c.application],
        { queryParams: { compare: `${c.fromState}..${c.toState}` } });
    }
  }

  /** Asks for the state until the comparison ends; one started here then opens in the comparison mode. */
  private follow(): void {
    clearTimeout(this.timer);
    this.timer = setTimeout(() => {
      this.api.currentCodeComparison().then((comparison) => {
        this.comparison.set(comparison);
        if (comparison?.running) {
          this.follow();
          return;
        }
        this.running.set(false);
        if (this.startedHere && comparison?.result === 'success' && !comparison.same) {
          this.open(comparison);
        }
      }, (error: unknown) => {
        this.running.set(false);
        this.problem.set(problemOf(error).detail);
      });
    }, POLL_MILLIS);
  }

  ngOnDestroy(): void {
    clearTimeout(this.timer);
    clearInterval(this.clock);
  }
}
