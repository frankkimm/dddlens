import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { Figures, HistoryEntry, HistoryView } from '../core/api/types';
import { Comparison, WORKING, shortState } from '../core/comparison';
import { I18n, TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { WhenPipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { Trend, TrendPoint } from '../ui/trend';
import { CodeChangesList } from '../ui/code-changes';
import { CliCommand, argument } from '../ui/cli-command';

const PAGE = 20;

/** Key figures the history shows, with the text of their name. */
const FIGURES: { key: string; name: TextKey; value: (figures: Figures) => number }[] = [
  { key: 'types', name: 'types', value: (f) => f.types },
  { key: 'withoutRole', name: 'withoutRole', value: (f) => f.withoutRole },
  { key: 'findings', name: 'findings', value: (f) => Object.values(f.findings).reduce((sum, n) => sum + n, 0) },
  { key: 'errors', name: 'errors', value: (f) => f.findings['ERROR'] ?? 0 },
  { key: 'aggregates', name: 'aggregates', value: (f) => f.aggregates },
  { key: 'largestAggregate', name: 'largestAggregate', value: (f) => f.largestAggregate },
  { key: 'ports', name: 'ports', value: (f) => f.ports },
  { key: 'adapters', name: 'adapters', value: (f) => f.adapters },
  { key: 'useCases', name: 'useCases', value: (f) => f.useCases },
  { key: 'interfaces', name: 'interfaces', value: (f) => f.interfaces },
];

const REASONS: Record<string, TextKey> = {
  NO_REPOSITORY: 'historyNoRepository', IGNORED: 'historyIgnored', EMPTY: 'historyEmpty',
};

/**
 * The history of an application or of the whole workspace: every commit that changed a model export, with key
 * figures and their development; two states chosen open the comparison in the usual views.
 */
@Component({
  selector: 'dl-history',
  imports: [ProblemNote, Trend, WhenPipe, CodeChangesList, CliCommand, RouterLink],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('history') }} · {{ v.subject.label }}</h1>
          @if (v.repository) { <p class="sub">{{ i18n.t('repository') }}: <code>{{ v.repository }}</code></p> }
          @if (v.reason) {
            <p class="note info">{{ i18n.t(reason(v.reason)) }}
              @if (v.reason !== 'NO_REPOSITORY') {
                @if (app(); as a) {
                  {{ i18n.t('historyFromSources') }}
                  <a [routerLink]="['/app', a, 'compare-states']">{{ i18n.t('compareStatesTitle') }}</a>
                } @else { {{ i18n.t('historyFromSourcesOfApplication') }} }
              }
            </p>
          }
        </section>
        @if (points().length > 1) {
          <section class="card" aria-labelledby="trend-title">
            <div class="trend-head">
              <h2 id="trend-title">{{ i18n.t('trend') }}: {{ i18n.t(figure().name) }}</h2>
              <label for="figure" class="visually-hidden">{{ i18n.t('figure') }}</label>
              <select id="figure" class="field" [value]="figureKey()" (change)="figureKey.set($any($event.target).value)">
                @for (f of figures; track f.key) { <option [value]="f.key">{{ i18n.t(f.name) }}</option> }
              </select>
            </div>
            <dl-trend [points]="points()" [name]="i18n.t(figure().name)" />
          </section>
        }
        @if (entries().length > 0) {
          <section class="card" aria-labelledby="states-title">
            <div class="trend-head">
              <h2 id="states-title">{{ i18n.t('states') }}</h2>
              <button class="btn primary" type="button" [disabled]="chosen().length !== 2" (click)="compare(v)">
                {{ i18n.t('compareStates') }}</button>
            </div>
            <p class="sub">{{ i18n.t('chooseTwo') }}</p>
            @if (chosen().length === 2) { <dl-cli-command [command]="command()" /> }
            <div class="scroll">
              <table class="list">
                <thead>
                  <tr>
                    <th scope="col"><span class="visually-hidden">{{ i18n.t('choose') }}</span></th>
                    <th scope="col">{{ i18n.t('state') }}</th>
                    <th scope="col">{{ i18n.t('message') }}</th>
                    <th scope="col">{{ i18n.t('project') }}</th>
                    <th scope="col" class="num">{{ i18n.t('types') }}</th>
                    <th scope="col" class="num">{{ i18n.t('withoutRole') }}</th>
                    <th scope="col" class="num">{{ i18n.t('findingsBySeverity') }}</th>
                    <th scope="col" class="num">{{ i18n.t('aggregates') }}</th>
                    <th scope="col" class="num">{{ i18n.t('portsAdapters') }}</th>
                    <th scope="col" class="num">{{ i18n.t('useCases') }}</th>
                    <th scope="col" class="num">{{ i18n.t('interfaces') }}</th>
                  </tr>
                </thead>
                <tbody>
                  @for (entry of entries(); track entry.id; let i = $index) {
                    <tr [class.working]="entry.id === working">
                      <td><input type="checkbox" [attr.aria-label]="i18n.t('choose') + ' ' + stateName(entry)"
                        [checked]="chosen().includes(entry.id)" [disabled]="!entry.figures || (chosen().length === 2 && !chosen().includes(entry.id))"
                        (change)="toggle(entry.id)"></td>
                      <td>
                        @if (entry.id === working) {
                          <span class="tag warn">{{ i18n.t('notRecorded') }}</span>
                        } @else {
                          <code>{{ shortState(entry.id) }}</code><br><small class="sub">{{ entry.time | when }} · {{ entry.author }}</small>
                        }
                      </td>
                      <td>{{ entry.subject ?? '' }}
                        @if (entry.problem) { <br><small class="sub">{{ i18n.t('unreadableState') }}: {{ entry.problem }}</small> }
                        @if (previous(i); as before) {
                          <br><button class="link" type="button" [attr.aria-expanded]="expanded() === entry.id"
                            (click)="expanded.set(expanded() === entry.id ? undefined : entry.id)">{{ i18n.t('codeSincePrevious') }}</button>
                        }</td>
                      <td><code>{{ entry.project ?? '–' }}</code></td>
                      @if (entry.figures; as f) {
                        <td class="num">{{ f.types }}</td>
                        <td class="num">{{ f.withoutRole }}</td>
                        <td class="num">{{ f.findings['ERROR'] ?? 0 }} / {{ f.findings['WARNING'] ?? 0 }} / {{ f.findings['INFO'] ?? 0 }}</td>
                        <td class="num">{{ f.aggregates }} ({{ i18n.t('largest') }} {{ f.largestAggregate }})</td>
                        <td class="num">{{ f.ports }} / {{ f.adapters }}</td>
                        <td class="num">{{ f.useCases }}</td>
                        <td class="num">{{ f.interfaces }}</td>
                      } @else {
                        <td colspan="7" class="sub">–</td>
                      }
                    </tr>
                    @if (expanded() === entry.id && previous(i); as before) {
                      <tr class="code"><td colspan="11"><dl-code-changes [app]="app()" [from]="before.id" [to]="entry.id" /></td></tr>
                    }
                  }
                </tbody>
              </table>
            </div>
            @if (more()) {
              <button class="btn" type="button" [disabled]="loadingMore()" (click)="loadMore()">{{ i18n.t('olderStates') }}</button>
            }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .trend-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
    .trend-head h2 { font-size: 15px; margin: 0; }
    .scroll { overflow-x: auto; }
    .num { text-align: right; white-space: nowrap; }
    tr.working td { background: var(--warn-soft); }
    tr.code td { background: var(--bg); }
    .link { background: none; border: 0; padding: 0; color: var(--accent-text); cursor: pointer; font-size: 12px; }
    .link:hover { text-decoration: underline; }`,
})
export class HistoryPage {
  /** The application; none for the whole workspace. */
  readonly app = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly comparison = inject(Comparison);
  protected readonly working = WORKING;
  protected readonly figures = FIGURES;
  protected readonly shortState = shortState;

  protected readonly view = load(() => this.app(), (app) => this.api.history(app, 0, PAGE));
  private readonly older = signal<HistoryEntry[]>([]);
  protected readonly more = signal(false);
  protected readonly loadingMore = signal(false);
  protected readonly chosen = signal<string[]>([]);
  protected readonly figureKey = signal('types');
  /** The state whose changes of the code are open. */
  protected readonly expanded = signal<string | undefined>(undefined);

  protected readonly entries = computed(() => [...(this.view.value()?.entries ?? []), ...this.older()]);
  protected readonly figure = computed(() => FIGURES.find((f) => f.key === this.figureKey()) ?? FIGURES[0]);
  /** The development of the chosen figure, oldest state left. */
  protected readonly points = computed<TrendPoint[]>(() => this.entries()
    .filter((entry) => !!entry.figures)
    .map((entry) => ({ label: this.stateName(entry), value: this.figure().value(entry.figures!) }))
    .reverse());

  constructor() {
    const page = inject(Page);
    effect(() => {
      const app = this.app();
      const crumbs = app ? appCrumbs(this.i18n.t('system'), app)
        : [{ label: this.i18n.t('system'), link: ['/system'] }];
      page.set([...crumbs, { label: this.i18n.t('history'), link: app ? ['/app', app, 'history'] : ['/history'] }],
        'helpHistory');
    });
    effect(() => {
      const first = this.view.value();
      this.older.set([]);
      this.more.set(first?.more ?? false);
    });
  }

  /** The recorded state before the one at this position, to compare the code with; none for the oldest. */
  protected previous(index: number): HistoryEntry | undefined {
    const before = this.entries()[index + 1];
    return before && before.id !== WORKING ? before : undefined;
  }

  protected reason(reason: string): TextKey {
    return REASONS[reason] ?? 'historyEmpty';
  }

  protected stateName(entry: HistoryEntry): string {
    return entry.id === WORKING ? this.i18n.t('notRecorded') : shortState(entry.id);
  }

  protected toggle(id: string): void {
    const chosen = this.chosen();
    this.chosen.set(chosen.includes(id) ? chosen.filter((each) => each !== id) : [...chosen, id].slice(-2));
  }

  /** Compares the older of the two chosen states with the newer one in the view of the subject. */
  /** The same comparison as a command of the command line; the state not recorded yet is what the working copy has. */
  protected command(): string {
    const order = this.entries().map((entry) => entry.id);
    const [newer, older] = [...this.chosen()].sort((a, b) => order.indexOf(a) - order.indexOf(b));
    const app = this.app();
    return `dddlens diff --workspace {workspace} --from ${argument(older)}`
      + (newer === WORKING ? '' : ` --to ${argument(newer)}`) + (app ? ` ${argument(app)}` : '');
  }

  protected compare(view: HistoryView): void {
    const order = this.entries().map((entry) => entry.id);
    const [newer, older] = [...this.chosen()].sort((a, b) => order.indexOf(a) - order.indexOf(b));
    const app = this.app();
    this.comparison.start(older, newer, app ? ['/app', app] : view.subject.kind === 'SYSTEM' ? ['/system'] : ['/']);
  }

  protected loadMore(): void {
    this.loadingMore.set(true);
    this.api.history(this.app(), this.entries().length - this.workingCount(), PAGE).then((page) => {
      this.older.update((older) => [...older, ...page.entries.filter((entry) => entry.id !== WORKING)]);
      this.more.set(page.more);
      this.loadingMore.set(false);
    }, () => this.loadingMore.set(false));
  }

  private workingCount(): number {
    return this.entries().some((entry) => entry.id === WORKING) ? 1 : 0;
  }
}
