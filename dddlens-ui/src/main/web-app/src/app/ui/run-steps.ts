import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { FullRun, RunStep } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { duration } from './format';

const STEPS: Record<string, TextKey> = {
  WAITING: 'stepWaiting', START: 'stepStart', BUILD: 'stepBuild', RESOLUTION: 'stepResolution',
  ANALYSIS: 'stepAnalysis', OUTPUT: 'stepOutput', DONE: 'stepDone',
};
const PHASES = ['BUILD', 'RESOLUTION', 'ANALYSIS', 'OUTPUT'];
/** What a step counts, where it counts. */
const COUNTED: Record<string, TextKey> = {
  RESOLUTION: 'countRESOLUTION', ANALYSIS: 'countANALYSIS', OUTPUT: 'countOUTPUT',
};
/** The steps whose count is shown with a bar; the others only as text. */
const BARS = new Set(['ANALYSIS', 'OUTPUT']);
/** The step a failure stage belongs to. */
const FAILED_AT: Record<string, string> = {
  FETCH: 'BUILD', BUILD: 'BUILD', RESOLUTION: 'RESOLUTION', CONFIGURATION: 'ANALYSIS', COMPILATION: 'ANALYSIS',
  GENERATION: 'OUTPUT',
};
type PhaseState = 'done' | 'active' | 'failed' | 'skipped' | 'open';
const MARKS: Record<PhaseState, string> = { done: '✓', active: '●', failed: '✗', skipped: '–', open: '○' };
const STATES: Record<PhaseState, TextKey> = { done: 'phaseDone', active: 'phaseActive', failed: 'phaseFailed',
  skipped: 'phaseSkipped', open: 'phaseOpen' };

/**
 * The applications of a full run, each with the list of its steps ticked off and their times, the count of the
 * running step, the last line of its build, the cause of a failure and its build log; the panel of the run and the
 * view of the run show it alike. Running times count on every second.
 */
@Component({
  selector: 'dl-run-steps',
  imports: [RouterLink],
  template: `
    <p class="elapsed sub"><span>{{ i18n.t('runElapsed') }} <b class="time">{{ total() }}</b></span>
      @if (!run().images) { <span>· {{ i18n.t('runWithoutImages') }}</span> }</p>
    <ul class="steps">
      @for (step of run().applications; track step.application) {
        @if (step.context) {
          <li class="context">
            <b>{{ step.application }}</b>
            <span class="sub">{{ i18n.t(step.step !== 'DONE' ? 'contextReading' : step.result === 'success' ? 'contextRead' : 'contextFailed') }}</span>
          </li>
        } @else {
        <li>
          <b>{{ step.application }}</b>
          @if (step.result === 'failed') { <span class="tag del">{{ i18n.t('stepFailed') }} {{ step.failureStage }}</span> }
          @if (step.result === 'success') { <span class="tag new">ok</span> }
          @if (step.started) { <span class="sub time">{{ since(step.started, step.finished) }}</span> }
          @if (step.basis) { <span class="sub">{{ i18n.t(step.basis === 'sources' ? 'basisSources' : 'basisClasses') }}</span> }
          <ol class="phases">
            @for (phase of phases; track phase) {
              @let s = state(step, phase);
              <li [class]="s" [title]="i18n.t(states[s])"><span class="mark" aria-hidden="true">{{ marks[s] }}</span>{{ stepText(phase) }}@if (phaseTime(step, phase); as t) { <span class="sub time">{{ t }}</span> }<span class="visually-hidden">: {{ i18n.t(states[s]) }}</span></li>
            }
          </ol>
          @if (step.total !== null && step.done !== null && step.step !== 'DONE') {
            <div class="count">
              @if (bar(step.step)) {
                <progress [max]="step.total || 1" [value]="step.done" [attr.aria-label]="stepText(step.step)"></progress>
              }
              <small class="sub mono line">{{ countText(step) }}</small>
            </div>
          }
          @if (step.line && step.step === 'BUILD') { <small class="sub mono line">{{ step.line }}</small> }
          @if (step.failure) { <small class="sub">{{ step.failure }}</small> }
          <span class="links">
            @if (step.buildLog) { <a class="log" [href]="fileUrl(step.buildLog)" target="_blank" rel="noopener">{{ i18n.t('buildLog') }}</a> }
            @if (step.result === 'failed') { <a class="log" routerLink="/log">{{ i18n.t('serverLog') }}</a> }
          </span>
        </li>
        }
      }
    </ul>`,
  styles: `
    .elapsed { margin: 0 0 6px; display: flex; flex-wrap: wrap; gap: 4px; }
    .time { font-variant-numeric: tabular-nums; }
    .steps { margin: 0; padding-left: 18px; display: flex; flex-direction: column; gap: 6px; }
    .steps small { display: block; }
    .phases { list-style: none; margin: 4px 0 0; padding: 0; display: flex; flex-wrap: wrap; gap: 4px 14px; }
    .phases li { display: inline-flex; gap: 4px; align-items: baseline; color: var(--muted); }
    .phases li.done, .phases li.active { color: var(--fg); }
    .phases li.active { font-weight: 600; }
    .phases li.failed { color: var(--del); font-weight: 600; }
    .phases li.skipped { text-decoration: line-through; }
    .phases .mark { width: 1em; text-align: center; }
    .phases .time { font-weight: 400; }
    .count { display: flex; flex-direction: column; gap: 2px; margin-top: 4px; }
    .count progress { width: 100%; max-width: 360px; height: 8px; }
    .links { display: flex; gap: 12px; flex-wrap: wrap; }
    .log { display: inline-block; margin-top: 4px; }
    .line { overflow-wrap: anywhere; }`,
})
export class RunSteps {
  readonly run = input.required<FullRun>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly phases = PHASES;
  protected readonly marks = MARKS;
  protected readonly states = STATES;
  /** The clock of the running times, set anew every second while the run goes on. */
  private readonly now = signal(Date.now());
  protected readonly total = computed(() => this.since(this.run().started, this.run().finished));

  constructor() {
    let timer: ReturnType<typeof setInterval> | undefined;
    effect(() => {
      const running = this.run().running;
      clearInterval(timer);
      timer = undefined;
      this.now.set(Date.now());
      if (running) {
        timer = setInterval(() => this.now.set(Date.now()), 1000);
      }
    });
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  /**
   * Where a step of an application stands: done, running, failed, skipped (build switched off, or the application
   * has no build and the run went past it) or still open.
   */
  protected state(step: RunStep, phase: string): PhaseState {
    const at = PHASES.indexOf(phase);
    const current = step.step === 'DONE' ? PHASES.length : PHASES.indexOf(step.step);
    if (phase === 'BUILD' && (!this.run().build || (!step.built && (current > at || step.result != null)))) {
      return 'skipped';
    }
    if (step.result === 'failed') {
      const failed = PHASES.indexOf(FAILED_AT[step.failureStage ?? ''] ?? 'OUTPUT');
      return at < failed ? 'done' : at === failed ? 'failed' : 'open';
    }
    return current < 0 || at > current ? 'open' : at === current ? 'active' : 'done';
  }

  /**
   * The time from a start to an end, or to now while it goes on; what was still going on when the run ended stops
   * at the end of the run.
   */
  protected since(started: string, finished: string | null | undefined): string {
    const ended = this.run().finished;
    const end = finished ? Date.parse(finished) : ended ? Date.parse(ended) : this.now();
    return duration((end - Date.parse(started)) / 1000);
  }

  /** The time of a step of an application: its duration, or the time so far while it runs. */
  protected phaseTime(step: RunStep, phase: string): string | null {
    const time = step.phases.find((candidate) => candidate.step === phase);
    return time ? this.since(time.started, time.finished) : null;
  }

  protected bar(step: string): boolean {
    return BARS.has(step);
  }

  /** The count of the running step, e.g. "Klassen 120/1000 · OrderService". */
  protected countText(step: RunStep): string {
    const what = COUNTED[step.step] ? this.i18n.t(COUNTED[step.step]) : '';
    return `${what} ${step.done}/${step.total}${step.item ? ` · ${step.item}` : ''}`.trim();
  }

  protected fileUrl(path: string): string {
    return this.api.fileUrl(path);
  }

  protected stepText(step: string): string {
    return STEPS[step] ? this.i18n.t(STEPS[step]) : step;
  }
}
