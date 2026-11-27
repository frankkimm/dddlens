import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { AnalysisView, Deviation, Problem, ProposedRule } from '../core/api/types';
import { Fix } from '../core/fix';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { RuleEdit } from '../core/rule-edit';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { CliCommand, argument } from '../ui/cli-command';

/** Key of the ignored proposals in the storage of this browser window. */
const IGNORED = 'dddlens.ignored';

/**
 * Proposals of the analysis for an application: profile, agreement and the types where the analysis says something
 * else than the configuration. Adopting goes through the panel with preview; ignoring applies to this window only.
 */
@Component({
  selector: 'dl-analysis',
  imports: [RefLink, ProblemNote, CliCommand],
  template: `
    <div class="stack">
      <section class="card head">
        <div>
          <h1 class="title">{{ i18n.t('analysis') }}</h1>
          @if (result(); as r) {
            @if (r.run) {
              <p class="sub">{{ i18n.t('profile') }} <b>{{ r.profile }}</b> · {{ r.status }}
                @if (r.agreement !== null) { · {{ i18n.t('agreement') }} <b>{{ percent(r.agreement) }}</b> }
                · {{ r.deviations.length }} {{ i18n.t('deviations') }}</p>
            } @else {
              <p class="sub">{{ i18n.t('analysisNotRun') }}</p>
            }
          }
        </div>
        <button class="btn primary" type="button" [disabled]="running()" (click)="start()">
          {{ running() ? i18n.t('analysing') : result()?.run ? i18n.t('restartAnalysis') : i18n.t('startAnalysis') }}
        </button>
        <dl-cli-command [command]="'dddlens analyze {workspace} ' + quoted(app())" />
      </section>
      @if (problem(); as p) {
        <dl-problem [problem]="p" />
      } @else if (view.problem(); as p) {
        <dl-problem [problem]="p" />
      }
      @if (result(); as r) {
        @if (r.run) {
          <section class="card">
            <div class="table-head">
              <h2 class="h3">{{ i18n.t('deviations') }}</h2>
              @if (ignoredCount() > 0) {
                <label class="sub"><input type="checkbox" [checked]="showIgnored()" (change)="showIgnored.set(!showIgnored())">
                  {{ i18n.t('showIgnored') }} ({{ ignoredCount() }})</label>
              }
            </div>
            <div class="scroll-x">
              <table>
                <thead><tr>
                  <th scope="col">{{ i18n.t('typeName') }}</th><th scope="col">{{ i18n.t('configured') }}</th>
                  <th scope="col">{{ i18n.t('analysisSays') }}</th><th scope="col">{{ i18n.t('signs') }}</th>
                  <th scope="col">{{ i18n.t('confidence') }}</th><th scope="col"><span class="visually-hidden">{{ i18n.t('fix') }}</span></th>
                </tr></thead>
                <tbody>
                  @for (row of visible(); track row.type.id) {
                    <tr [class.ignored]="isIgnored(row)">
                      <td><dl-ref [ref]="row.type" /></td>
                      <td>{{ row.existing.length > 0 ? row.existing.join(', ') : i18n.t('noRoleNow') }}
                        @if (row.source) { <small class="sub mono">{{ row.source }}</small> }
                        @if (row.entry) { <small class="sub">{{ i18n.t('entryKept') }}</small> }</td>
                      <td><b>{{ row.proposal.roles.length > 0 ? row.proposal.roles.join(', ') : i18n.t('noRoleNow') }}</b>
                        @if (row.proposal.rule) { <small class="sub mono">rule {{ row.proposal.rule }}</small> }</td>
                      <td><small>{{ row.proposal.evidence.join(' · ') }}</small></td>
                      <td>@if (row.proposal.confidence) { <span class="tag">{{ row.proposal.confidence }}</span> }</td>
                      <td class="actions">
                        @if (row.proposal.roles.length > 0) {
                          <button class="btn small" type="button" (click)="adopt(row)">{{ i18n.t('adopt') }}</button>
                        }
                        @if (isIgnored(row)) {
                          <span class="sub">{{ i18n.t('ignored') }}</span>
                        } @else {
                          <button class="btn small" type="button" (click)="ignore(row)">{{ i18n.t('ignore') }}</button>
                        }
                      </td>
                    </tr>
                  } @empty {
                    <tr><td colspan="6" class="sub">{{ i18n.t('noDeviations') }}</td></tr>
                  }
                </tbody>
              </table>
            </div>
          </section>
          @if (r.rules.length > 0) {
            <section class="card">
              <h2 class="h3">{{ i18n.t('proposedRules') }}</h2>
              @for (rule of r.rules; track rule.id) {
                <div class="row"><span class="row-left"><code>{{ rule.id }}</code> {{ rule.pattern }} → <b>{{ rule.roles.join(', ') }}</b>
                  <span class="sub">{{ rule.matches }} {{ i18n.t('matches') }} · {{ rule.confidence }}</span></span>
                  <button class="btn small" type="button" (click)="adoptRule(rule)" [attr.aria-label]="i18n.t('adoptRule') + ' ' + rule.id">{{ i18n.t('adoptRule') }}</button></div>
              }
            </section>
          }
        }
      }
    </div>`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .head { display: flex; justify-content: space-between; gap: 12px; align-items: flex-start; flex-wrap: wrap; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .table-head { display: flex; justify-content: space-between; gap: 8px; align-items: center; }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th { text-align: left; font-weight: 600; color: var(--muted); padding: 6px 8px; border-bottom: 1px solid var(--line); }
    td { padding: 6px 8px; border-bottom: 1px solid var(--line); vertical-align: top; }
    td small { display: block; }
    .actions { white-space: nowrap; display: flex; gap: 6px; align-items: center; }
    tr.ignored td { opacity: .6; }`,
})
export class AnalysisPage {
  readonly app = input.required<string>();
  protected readonly quoted = argument;
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly fix = inject(Fix);
  private readonly edit = inject(RuleEdit);
  protected readonly view = load(() => this.app(), (app) => this.api.analysis(app));
  private readonly started = signal<AnalysisView | undefined>(undefined);
  protected readonly result = computed(() => this.started() ?? this.view.value());
  protected readonly running = signal(false);
  protected readonly problem = signal<Problem | undefined>(undefined);
  protected readonly showIgnored = signal(false);
  private readonly ignored = signal<ReadonlySet<string>>(readIgnored());
  protected readonly ignoredCount = computed(() => (this.result()?.deviations ?? [])
    .filter((row) => this.isIgnored(row)).length);
  protected readonly visible = computed(() => (this.result()?.deviations ?? [])
    .filter((row) => this.showIgnored() || !this.isIgnored(row)));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('analysis'), link: ['/app', this.app(), 'analysis'] }], 'helpAnalysis'));
    effect(() => {
      // a newer answer of the server (after a correction) replaces the result of the start
      if (this.view.value()) {
        this.started.set(undefined);
      }
    });
  }

  protected start(): void {
    this.running.set(true);
    this.problem.set(undefined);
    this.api.startAnalysis(this.app()).then((result) => {
      this.running.set(false);
      this.started.set(result);
    }, (error: unknown) => {
      this.running.set(false);
      this.problem.set(problemOf(error));
    });
  }

  protected adoptRule(rule: ProposedRule): void {
    this.edit.open({ app: this.app(), kind: 'ADD_RULE', adopted: true, rule: { id: rule.id, pattern: rule.pattern,
      kind: rule.kind, nameSuffix: rule.nameSuffix, supertype: rule.supertype, roles: rule.roles,
      priority: rule.priority, query: rule.query, ignore: false } });
  }

  protected adopt(row: Deviation): void {
    this.fix.open({ app: this.app(), type: row.type.id, label: row.type.label, adopt: true });
  }

  protected ignore(row: Deviation): void {
    const next = new Set(this.ignored());
    next.add(this.key(row));
    this.ignored.set(next);
    try {
      sessionStorage.setItem(IGNORED, JSON.stringify([...next]));
    } catch {
      // without storage the choice holds until the page is left
    }
  }

  protected isIgnored(row: Deviation): boolean {
    return this.ignored().has(this.key(row));
  }

  protected percent(value: number): string {
    return Math.round(value * 100) + ' %';
  }

  private key(row: Deviation): string {
    return `${this.app()}|${row.type.id}|${row.proposal.roles.join(',')}`;
  }
}

function readIgnored(): ReadonlySet<string> {
  try {
    return new Set(JSON.parse(sessionStorage.getItem(IGNORED) ?? '[]') as string[]);
  } catch {
    return new Set();
  }
}
