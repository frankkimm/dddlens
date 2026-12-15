import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { DomSanitizer, type SafeHtml } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { DeploymentFinding, DeploymentResourceView, MatrixCell, TreeCard } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Runs } from '../core/runs';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { SourceCode } from '../ui/source-code';
import { Properties } from './properties';
import { EnvironmentComparison } from './environment-comparison';
import { Reachability } from './reachability';

/** The text of a matrix cell: charts with version and the images. */
function cellText(cell: MatrixCell): string {
  return cell.charts.join(', ');
}

/** The environment matrix: per application and environment what is delivered, with definitions and catalogue. */
@Component({
  selector: 'dl-deployment',
  imports: [NgTemplateOutlet, RouterLink, RefLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card scroll-x" aria-labelledby="matrix">
          <h1 id="matrix" class="title">{{ i18n.t('ops.title') }}</h1>
          @if (v.rows.length === 0) {
            @if (extensionMissing(v.findings)) {
              <p class="note warn extension-missing" role="note">{{ i18n.t('ops.extensionMissing') }}</p>
            } @else {
              <p class="sub">{{ i18n.t('ops.none') }}</p>
            }
          } @else if (v.layout.rotated) {
            <p class="sub rotated-note">{{ i18n.t('ops.rotatedNote').replace('{0}', '' + v.layout.threshold) }}</p>
            <table class="t matrix rotated">
              <thead><tr><th scope="col">{{ i18n.t('ops.environment') }}</th>
                @for (row of v.rows; track row.application.id) {
                  <th scope="col"><dl-ref [ref]="row.application" />@if (row.component) {<br><span class="sub">{{ row.component }}</span>}</th>
                }</tr></thead>
              @for (group of v.layout.groups; track group.name; let g = $index) {
                @if (v.layout.basis !== 'NONE') {
                  <tbody><tr class="group"><th scope="rowgroup" [attr.colspan]="v.rows.length + 1">
                    <ng-container *ngTemplateOutlet="foldTemplate; context: { $implicit: group, key: 'matrix-' + g, basis: v.layout.basis }" />
                  </th></tr></tbody>
                }
                <tbody [id]="'matrix-' + g" [hidden]="closed().has('matrix-' + g)">
                  @for (environment of group.environments; track environment) {
                    <tr><th scope="row">{{ environment }}@if (namespaceOf(v.environments, environment); as ns) {<br><span class="mono sub">{{ ns }}</span>}</th>
                      @for (row of v.rows; track row.application.id) {
                        <td><ng-container *ngTemplateOutlet="cellTemplate; context: { $implicit: cellAt(row.cells, v.environments, environment), app: row.application.id }" /></td>
                      }</tr>
                  }
                </tbody>
              }
            </table>
          } @else {
            <table class="t matrix">
              <thead><tr><th scope="col">{{ i18n.t('application') }}</th>
                @for (environment of v.environments; track environment.id) {
                  <th scope="col">{{ environment.id }}@if (environment.namespace) {<br><span class="mono sub">{{ environment.namespace }}</span>}</th>
                }</tr></thead>
              <tbody>
                @for (row of v.rows; track row.application.id; let i = $index) {
                  @if (grouped(v.rows) && (i === 0 || v.rows[i - 1].system !== row.system)) {
                    <tr class="group"><th scope="rowgroup" [attr.colspan]="v.environments.length + 1">{{ row.system ?? i18n.t('ops.withoutSystem') }}</th></tr>
                  }
                  <tr>
                    <th scope="row"><dl-ref [ref]="row.application" />
                      @if (row.component) { <br><span class="sub">{{ row.component }}</span> }</th>
                    @for (cell of row.cells; track $index) {
                      <td><ng-container *ngTemplateOutlet="cellTemplate; context: { $implicit: cell, app: row.application.id }" /></td>
                    }
                  </tr>
                }
              </tbody>
            </table>
          }
        </section>
        @if (v.processes.length > 0) {
          <section class="card scroll-x processes" aria-labelledby="processes">
            <h2 id="processes" class="h3">{{ i18n.t('ops.processes') }}</h2>
            <p class="sub">{{ i18n.t('ops.processesNote') }}</p>
            @if (v.layout.rotated) {
            <table class="t matrix rotated">
              <thead><tr><th scope="col">{{ i18n.t('ops.environment') }}</th>
                @for (row of v.processes; track row.application.id + '/' + row.process.id) {
                  <th scope="col" [class.differs]="row.differs"><dl-ref [ref]="row.process" /><br><span class="sub">{{ row.application.label }}</span></th>
                }</tr></thead>
              @for (group of v.layout.groups; track group.name; let g = $index) {
                @if (v.layout.basis !== 'NONE') {
                  <tbody><tr class="group"><th scope="rowgroup" [attr.colspan]="v.processes.length + 1">
                    <ng-container *ngTemplateOutlet="foldTemplate; context: { $implicit: group, key: 'processes-' + g, basis: v.layout.basis }" />
                  </th></tr></tbody>
                }
                <tbody [id]="'processes-' + g" [hidden]="closed().has('processes-' + g)">
                  @for (environment of group.environments; track environment) {
                    <tr><th scope="row">{{ environment }}</th>
                      @for (row of v.processes; track row.application.id + '/' + row.process.id) {
                        <td><ng-container *ngTemplateOutlet="versionTemplate; context: { $implicit: cellAt(row.cells, v.environments, environment), app: row.application.id }" /></td>
                      }</tr>
                  }
                </tbody>
              }
            </table>
            } @else {
            <table class="t matrix">
              <thead><tr><th scope="col">{{ i18n.t('ops.process') }}</th><th scope="col">{{ i18n.t('application') }}</th>
                @for (environment of v.environments; track environment.id) { <th scope="col">{{ environment.id }}</th> }</tr></thead>
              <tbody>
                @for (row of v.processes; track row.application.id + '/' + row.process.id) {
                  <tr [class.differs]="row.differs">
                    <th scope="row"><dl-ref [ref]="row.process" />
                      @if (row.process.label !== row.process.id) { <br><span class="mono sub">{{ row.process.id }}</span> }</th>
                    <td><dl-ref [ref]="row.application" /></td>
                    @for (cell of row.cells; track $index) {
                      <td><ng-container *ngTemplateOutlet="versionTemplate; context: { $implicit: cell, app: row.application.id }" /></td>
                    }
                  </tr>
                }
              </tbody>
            </table>
            }
          </section>
        }
        <ng-template #cellTemplate let-cell let-app="app">
          @if (cell) {
            <a class="cell" [routerLink]="['/deployment', cell.environment, app]"
              [class.differs]="cell.differs" [attr.title]="cell.differs ? i18n.t('ops.differs') : null">
              <span class="mono">{{ text(cell) }}</span>
              @for (image of cell.images; track image) { <span class="mono sub">{{ image }}</span> }
              <span class="state">
                @if (cell.rendering !== 'RENDERED') { <span class="chip warn">{{ state(cell.rendering) }}</span> }
                @else { <span class="sub">{{ cell.resources }} {{ i18n.t('ops.resources') }}</span> }
                @if (cell.findings > 0) { <span class="chip warn">{{ cell.findings }} {{ i18n.t('findings') }}</span> }
              </span>
            </a>
          } @else { <span class="sub">–</span> }
        </ng-template>
        <ng-template #versionTemplate let-cell let-app="app">
          @if (cell) {
            <a class="cell" [routerLink]="['/deployment', cell.environment, app]"
              [class.differs]="cell.differs" [attr.title]="cell.differs ? i18n.t('ops.differs') : null">
              <span class="mono">{{ text(cell) }}</span>
              @for (image of cell.images; track image) { <span class="mono sub">{{ image }}</span> }
              @if (cell.differs) { <span class="chip accent">{{ i18n.t('ops.versionDiffers') }}</span> }
            </a>
          } @else { <span class="sub">–</span> }
        </ng-template>
        <ng-template #foldTemplate let-group let-key="key" let-basis="basis">
          <button type="button" class="fold" [attr.aria-expanded]="!closed().has(key)" [attr.aria-controls]="key"
            (click)="toggle(key)"><span aria-hidden="true">{{ closed().has(key) ? '▸' : '▾' }}</span>
            {{ groupName(group.name, basis) }} <span class="sub">({{ group.environments.length }})</span></button>
        </ng-template>
        @if (v.definitions.length > 0) {
          <section class="card scroll-x" aria-labelledby="definitions">
            <h2 id="definitions" class="h3">{{ i18n.t('ops.definitions') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('ops.definition') }}</th><th scope="col">{{ i18n.t('ops.kind') }}</th>
                <th scope="col">{{ i18n.t('ops.origin') }}</th></tr></thead>
              <tbody>
                @for (definition of v.definitions; track definition.id) {
                  <tr><td class="mono">{{ definition.id }}@if (definition.parent) { <br><span class="sub">← {{ definition.parent }}</span> }</td>
                    <td>{{ definition.kind }}</td>
                    <td class="mono">@if (definition.source?.web; as web) { <a [href]="web" target="_blank" rel="noopener">{{ definition.origin }}</a> }
                      @else { {{ definition.origin ?? '–' }} }</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
        @if (v.catalog.length > 0) {
          <section class="card scroll-x" aria-labelledby="catalog">
            <h2 id="catalog" class="h3">{{ i18n.t('ops.catalog') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('ops.component') }}</th><th scope="col">{{ i18n.t('ops.kind') }}</th>
                <th scope="col">{{ i18n.t('ops.productSystem') }}</th><th scope="col">{{ i18n.t('ops.owner') }}</th>
                <th scope="col">{{ i18n.t('application') }}</th><th scope="col">{{ i18n.t('ops.links') }}</th></tr></thead>
              <tbody>
                @for (entry of v.catalog; track entry.kind + entry.name) {
                  <tr><td>{{ entry.title || entry.name }}<br><span class="mono sub">{{ entry.file }}</span></td>
                    <td class="nowrap">{{ entry.kind }}</td><td>{{ entry.system ?? '–' }}</td><td>{{ entry.owner ?? '–' }}</td>
                    <td>@if (entry.application; as app) { <dl-ref [ref]="app" /> } @else if (entry.specification; as spec) { <dl-ref [ref]="spec" /> } @else { – }</td>
                    <td class="links">@for (link of entry.links; track link.url; let last = $last) { <a [href]="link.url" target="_blank" rel="noopener">{{ link.title }}</a>@if (!last) {<br>} } @empty { – }</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
        @if (v.findings.length > 0) {
          <section class="card scroll-x" aria-labelledby="ops-findings">
            <h2 id="ops-findings" class="h3">{{ i18n.t('findings') }}</h2>
            <table class="t">
              <tbody>
                @for (finding of v.findings; track $index; let i = $index) {
                  <tr><td class="mono nowrap">{{ finding.code ?? finding.category }}</td><td class="nowrap">{{ finding.application ?? '–' }}</td>
                    <td>{{ finding.message }}<br><span class="mono sub">{{ finding.subject }}</span>
                      @if (finding.category === 'chart-dependency-missing') {
                        <p class="note warn dependencies">{{ i18n.t('ops.dependencyHint') }}</p>
                      }</td>
                    <td class="nowrap">@if (fixable(finding)) {
                      <button type="button" class="btn small" [attr.aria-expanded]="fixing() === i"
                        (click)="openFix(i, finding)">{{ i18n.t('fix') }}</button> }</td></tr>
                  @if (fixing() === i) {
                    <tr><td colspan="4">
                      <form class="fix" (submit)="$event.preventDefault(); assign()">
                        <label>{{ i18n.t('application') }}
                          <select class="field" [value]="fixApp()" (change)="fixApp.set($any($event.target).value)">
                            <option value="">–</option>
                            @for (app of applications(); track app) { <option [value]="app" [selected]="app === fixApp()">{{ app }}</option> }
                          </select></label>
                        <label>{{ i18n.t('ops.fixImage') }}
                          <input class="field mono" [value]="fixImage()" (input)="fixImage.set($any($event.target).value)"></label>
                        <label>{{ i18n.t('ops.fixChart') }}
                          <input class="field mono" [value]="fixChart()" (input)="fixChart.set($any($event.target).value)"></label>
                        <button type="submit" class="btn small primary"
                          [disabled]="!fixApp() || (!fixImage().trim() && !fixChart().trim())">{{ i18n.t('assignChannel') }}</button>
                      </form>
                      <p class="sub">{{ i18n.t('ops.fixHelp') }}</p>
                    </td></tr>
                  }
                }
              </tbody>
            </table>
            @if (fixNote(); as note) { <p class="note" [class.ok]="note.ok" [class.error]="!note.ok" role="status">{{ note.text }}</p> }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }
    .matrix td { min-width: 160px; }
    .group th { text-align: left; font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); padding-top: 10px; }
    .cell { display: flex; flex-direction: column; gap: 2px; padding: 6px 8px; border: 1px solid var(--line);
      border-radius: var(--radius-box); text-decoration: none; color: inherit; }
    .cell:hover { background: var(--hover); }
    .cell.differs { border-color: var(--accent); box-shadow: inset 3px 0 0 var(--accent); }
    .state { display: flex; gap: 6px; flex-wrap: wrap; margin-top: 2px; }
    .chip.warn { color: var(--warn); background: var(--warn-soft); border-color: var(--warn); }
    .chip.accent { color: var(--accent-text); background: var(--accent-soft); border-color: var(--accent); align-self: flex-start; }
    .nowrap { white-space: nowrap; }
    .rotated td { min-width: 140px; }
    .rotated tbody th[scope=row] { white-space: nowrap; }
    .fold { display: inline-flex; gap: 6px; align-items: baseline; background: none; border: 0; padding: 2px 0; font: inherit;
      text-transform: none; letter-spacing: normal; color: var(--fg); cursor: pointer; }
    .fold:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
    .fix { display: flex; gap: 12px; flex-wrap: wrap; align-items: flex-end; }
    .fix label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--muted); }`,
})
export class DeploymentPage {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => 'all', () => this.api.deployment());
  private readonly status = load(() => 'status', () => this.api.status());
  /** The applications of the workspace a delivery can be assigned to. */
  protected readonly applications = computed(() => (this.status.value()?.applications ?? [])
    .map((card) => card.ref.id).sort());
  /** The finding whose fix panel is open. */
  protected readonly fixing = signal<number | undefined>(undefined);
  protected readonly fixApp = signal('');
  protected readonly fixImage = signal('');
  protected readonly fixChart = signal('');
  protected readonly fixNote = signal<{ ok: boolean; text: string } | undefined>(undefined);

  /** The groups of environments the reader closed, by table and position. */
  protected readonly closed = signal<ReadonlySet<string>>(new Set());

  /** Opens or closes a group of environments. */
  protected toggle(key: string): void {
    this.closed.update((keys) => {
      const next = new Set(keys);
      if (!next.delete(key)) {
        next.add(key);
      }
      return next;
    });
  }

  /** The heading of a group of environments: what they share. */
  protected groupName(name: string | null, basis: string): string {
    if (name === null) {
      return this.i18n.t(basis === 'CLUSTER' ? 'ops.groupWithoutCluster' : 'ops.groupFurther');
    }
    return basis === 'CLUSTER' ? this.i18n.t('ops.groupCluster').replace('{0}', name)
      : basis === 'FOLDER' ? this.i18n.t('ops.groupFolder').replace('{0}', name) : name;
  }

  /** The cell of an environment in a row that has one cell per environment in the order of the columns. */
  protected cellAt(cells: (MatrixCell | null)[], environments: { id: string }[], environment: string): MatrixCell | null {
    const index = environments.findIndex((column) => column.id === environment);
    return index < 0 ? null : cells[index] ?? null;
  }

  /** The namespace of an environment, if it has one. */
  protected namespaceOf(environments: { id: string; namespace: string | null }[], environment: string): string | null {
    return environments.find((column) => column.id === environment)?.namespace || null;
  }

  /** Whether the catalogue names a product system for any row, so that the rows are grouped by it. */
  protected grouped(rows: { system: string | null }[]): boolean {
    return rows.some((row) => row.system !== null);
  }

  /** Whether the deliveries could not be read at all: a finding about the workspace, not about an application. */
  protected extensionMissing(findings: DeploymentFinding[]): boolean {
    return findings.some((finding) => finding.category === 'deployment-not-rendered' && !finding.application);
  }

  /** Whether the workspace file can settle a finding: a workload of no or of several applications. */
  protected fixable(finding: DeploymentFinding): boolean {
    return finding.category === 'deployment-unassigned' || finding.category === 'deployment-ambiguous';
  }

  /** Opens the fix panel, filled with what the finding suggests. */
  protected openFix(index: number, finding: DeploymentFinding): void {
    if (this.fixing() === index) {
      this.fixing.set(undefined);
      return;
    }
    this.fixing.set(index);
    this.fixNote.set(undefined);
    this.fixApp.set(/perhaps ([^:]+):/.exec(finding.message)?.[1] ?? finding.application ?? '');
    this.fixImage.set(/name the image (\S+)/.exec(finding.message)?.[1] ?? '');
    this.fixChart.set('');
  }

  /** Writes the images and charts into the workspace file. */
  protected assign(): void {
    const images = this.fixImage().trim() ? [this.fixImage().trim()] : [];
    const charts = this.fixChart().trim() ? [this.fixChart().trim()] : [];
    this.api.assignDeployment(this.fixApp(), images, charts).then((result) => {
      this.fixing.set(undefined);
      this.fixNote.set({ ok: true, text: this.i18n.t('ops.assigned').replace('{0}', result.application)
        .replace('{1}', [...result.images, ...result.charts].join(', ')) });
    }, (error: unknown) => this.fixNote.set({ ok: false, text: problemOf(error).detail }));
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('ops.title'), link: ['/deployment'] }], 'ops.helpMatrix', []));
  }

  protected text(cell: MatrixCell): string {
    return cellText(cell);
  }

  protected state(rendering: string): string {
    return this.i18n.t(('ops.' + rendering) as TextKey) ?? rendering;
  }
}

/**
 * The operations of an application in one environment: switch of the environment on top, then the tabs resources,
 * properties per environment and reachability. The tab stays when the environment changes.
 */
@Component({
  selector: 'dl-deployment-tree',
  imports: [RouterLink, RefLink, ProblemNote, NgTemplateOutlet, SourceCode, Properties, Reachability,
    EnvironmentComparison],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">
            @if (icon('Deployment'); as svg) { <span class="ico big" aria-hidden="true" [innerHTML]="svg"></span> }
            <dl-ref [ref]="v.application" /> <span class="sub">{{ i18n.t('ops.environment') }} {{ v.environment }}</span></h1>
          <div class="row envs" role="group" [attr.aria-label]="i18n.t('ops.environment')">
            @for (environment of v.environments; track environment) {
              <a class="btn small" [class.primary]="environment === v.environment"
                [attr.aria-current]="environment === v.environment ? 'page' : null"
                [routerLink]="link(environment)">{{ environment }}</a>
            }
          </div>
          <div class="tabs" role="tablist">
            @for (entry of tabs; track entry.id) {
              <a role="tab" class="tab" [class.active]="entry.id === shownTab()" [attr.aria-selected]="entry.id === shownTab()"
                [routerLink]="link(v.environment, entry.id)">{{ i18n.t(entry.label) }}</a>
            }
          </div>
        </section>
        @if (shownTab() === 'resources') {
          @if (missingDependencies(v.sources); as missing) {
            <div class="note warn dependencies" role="note">
              <strong>{{ i18n.t('ops.dependencyMissing') }}</strong> <span class="mono">{{ missing }}</span>
              <p>{{ i18n.t('ops.dependencyHint') }}</p>
              <p class="actions">
                @for (card of missingCharts(v.sources); track card.id) {
                  <button type="button" class="btn small" [disabled]="fetching()" (click)="fetchDependencies(card)">
                    {{ fetching() ? i18n.t('ops.fetchingDependencies') : i18n.t('ops.fetchDependencies') }}
                    @if (missingCharts(v.sources).length > 1) { <span class="mono">{{ card.name }}</span> }</button>
                }
              </p>
              @if (fetched(); as note) {
                <p [class]="note.ok ? 'note ok' : 'note error'" role="status">{{ note.text }}
                  @if (note.ok) { <button type="button" class="btn small" (click)="rerun()">{{ i18n.t('ops.rerun') }}</button> }
                  @if (note.detail) { <br><span class="mono sub">{{ note.detail }}</span> }</p>
              }
            </div>
          }
          <section class="card tree" [attr.aria-label]="i18n.t('ops.resources')">
            <h2 class="visually-hidden">{{ i18n.t('ops.resources') }}</h2>
            <div class="srcs">
              @for (card of v.sources; track card.id) {
                <ng-container *ngTemplateOutlet="cardTemplate; context: { $implicit: card }" />
              }
            </div>
            <div class="link" aria-hidden="true"></div>
            <div class="frames">
              @for (frame of v.frames; track frame.namespace) {
                <div class="ns">
                  <div class="lbl">@if (icon('Namespace'); as svg) { <span class="ico" aria-hidden="true" [innerHTML]="svg"></span> }
                    <span class="mono">{{ frame.namespace }}</span></div>
                  @for (row of frame.rows; track row.group) {
                    <h3 class="group">{{ group(row.group) }}</h3>
                    <div class="cards">
                      @for (card of row.cards; track card.id) {
                        <ng-container *ngTemplateOutlet="cardTemplate; context: { $implicit: card }" />
                      }
                    </div>
                  }
                </div>
              }
            </div>
          </section>
          <ng-template #cardTemplate let-card>
            <button type="button" class="rc" [class.finding]="card.findings.length > 0" [class.picked]="picked()?.id === card.id"
              (click)="pick(card)" [attr.aria-pressed]="picked()?.id === card.id">
              @if (icon(card.kind); as svg) { <span class="ico" aria-hidden="true" [innerHTML]="svg"></span> }
              <span class="body">
                <span class="kind">{{ card.kind }}</span>
                <span class="name">{{ breakable(card.name) }}</span>
                @for (line of card.lines; track $index) { <span class="line">{{ line }}</span> }
                @for (finding of card.findings; track finding) { <span class="pill">{{ finding }}</span> }
              </span>
            </button>
          </ng-template>
          <section class="card detail" aria-live="polite" [attr.aria-label]="i18n.t('ops.detail')">
            @if (detail(); as d) {
              <div class="bar"><h2 class="h3">{{ d.kind }} <span class="mono">{{ d.name }}</span></h2>
                <button type="button" class="btn small" (click)="picked.set(undefined)">{{ i18n.t('ops.close') }}</button></div>
              <dl class="facts">
                @if (d.concept) { <dt>{{ i18n.t('ops.concept') }}</dt><dd>{{ d.concept }}</dd> }
                @for (fact of d.details; track fact.label) { <dt>{{ fact.label }}</dt><dd class="mono">{{ fact.value }}</dd> }
                @if (d.template) {
                  <dt>{{ i18n.t('ops.template') }}</dt>
                  <dd class="mono">@if (d.source?.web; as web) { <a [href]="web" target="_blank" rel="noopener">{{ d.template }}:{{ d.line }}</a> }
                    @else { {{ d.template }}:{{ d.line }} }</dd>
                }
                @if (labels(d).length > 0) { <dt>{{ i18n.t('ops.labels') }}</dt><dd class="mono">{{ labels(d).join(', ') }}</dd> }
                @if (d.references.length > 0) { <dt>{{ i18n.t('ops.references') }}</dt><dd class="mono">{{ d.references.join(', ') }}</dd> }
              </dl>
              @if (d.findings.length > 0) {
                <ul class="found">@for (finding of d.findings; track $index) { <li><span class="mono">{{ finding.code }}</span> {{ finding.message }}</li> }</ul>
              }
              @if (d.source; as src) { <dl-source-code [file]="src" [excerpt]="true" /> }
              @if (d.manifest) {
                <details class="manifest"><summary>{{ i18n.t('ops.manifest') }}</summary><pre class="yaml" tabindex="0">{{ d.manifest }}</pre></details>
              }
            } @else if (picked(); as card) {
              <div class="bar"><h2 class="h3">{{ card.kind }} <span class="mono">{{ card.name }}</span></h2>
                <button type="button" class="btn small" (click)="picked.set(undefined)">{{ i18n.t('ops.close') }}</button></div>
              @for (line of card.lines; track $index) { <p>{{ line }}</p> }
              @if (card.targetKind === 'PROCESS') {
                <p><a class="process-link" [routerLink]="['/app', app(), 'process', card.targetKey]">{{ i18n.t('ops.openProcess') }}</a></p>
              }
              @if (card.source; as src) { <dl-source-code [file]="src" [excerpt]="src.line > 0" /> }
            } @else {
              <p class="sub">{{ i18n.t('ops.pickCard') }}</p>
            }
          </section>
        } @else if (shownTab() === 'properties') {
          <dl-properties [app]="app()" [environment]="v.environment" />
        } @else if (shownTab() === 'reachability') {
          <dl-reachability [app]="app()" [environment]="v.environment" />
        } @else if (shownTab() === 'compare') {
          <dl-environment-comparison [app]="app()" [environment]="v.environment" [environments]="v.environments"
            [with]="with()" />
        } @else {
          <section class="card"><p class="sub">{{ i18n.t('ops.later') }}</p></section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .envs { gap: 6px; margin: 8px 0 12px; justify-content: flex-start; flex-wrap: wrap; padding: 0; border-top: 0; }
    .tabs { display: flex; gap: 18px; border-bottom: 1px solid var(--line); }
    .tab { padding: 6px 2px; color: var(--muted); text-decoration: none; border-bottom: 2px solid transparent; }
    .tab.active { color: var(--accent-text); border-bottom-color: var(--accent); font-weight: 600; }
    .tree { display: flex; align-items: stretch; gap: 0; overflow-x: auto; }
    .srcs { display: flex; flex-direction: column; gap: 10px; justify-content: center; width: 220px; flex: none; }
    .link { width: 36px; flex: none; position: relative; }
    .link::before { content: ""; position: absolute; left: 0; right: 6px; top: 50%; border-top: 2px solid var(--line); }
    .link::after { content: ""; position: absolute; right: 0; top: calc(50% - 5px); border: 5px solid transparent;
      border-left: 7px solid var(--muted); }
    .frames { flex: 1; display: flex; flex-direction: column; gap: 18px; min-width: 0; }
    .ns { border: 1.5px dashed var(--line); border-radius: var(--radius-card); padding: 22px 14px 14px; position: relative; }
    .ns > .lbl { position: absolute; top: -11px; left: 12px; background: var(--surface); padding: 0 6px; font-size: 12px;
      color: var(--muted); display: flex; gap: 6px; align-items: center; }
    .group { font-size: 12px; color: var(--muted); font-weight: 600; margin: 10px 0 6px; text-transform: none; letter-spacing: 0; }
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 10px; }
    .rc { display: flex; gap: 10px; align-items: flex-start; text-align: left; background: var(--surface); color: var(--fg);
      border: 1px solid var(--line); border-radius: var(--radius-box); padding: 10px; font: inherit; cursor: pointer; }
    .rc:hover { background: var(--hover); }
    .rc.finding { border-color: var(--warn); }
    .rc.picked { outline: 2px solid var(--accent); outline-offset: 1px; }
    .body { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
    .kind { font-size: 11px; letter-spacing: .04em; color: var(--muted); text-transform: uppercase; }
    .name { font-weight: 600; overflow-wrap: anywhere; }
    .line { font-size: 12px; color: var(--muted); overflow-wrap: anywhere; }
    .pill { font-size: 11px; font-weight: 600; color: var(--warn); background: var(--warn-soft); border-radius: 6px;
      padding: 2px 6px; margin-top: 4px; }
    .ico { display: inline-flex; width: 32px; height: 32px; flex: none; }
    .ico.big { width: 28px; height: 28px; }
    .ico ::ng-deep svg { width: 100%; height: 100%; }
    :host-context([data-theme='dark']) .ico { filter: brightness(1.25); }
    @media (prefers-color-scheme: dark) { :host-context(html:not([data-theme='light'])) .ico { filter: brightness(1.25); } }
    .detail .bar { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .facts { display: grid; grid-template-columns: max-content 1fr; gap: 4px 12px; margin: 8px 0; }
    .facts dt { color: var(--muted); font-size: 12px; }
    .facts dd { margin: 0; overflow-wrap: anywhere; }
    .manifest { margin: 8px 0; }
    .manifest summary { cursor: pointer; font-size: 13px; }
    .manifest pre { font: 12px/1.5 var(--mono); background: var(--bg); border: 1px solid var(--line); border-radius: 6px; padding: 8px; overflow: auto; max-height: 360px; margin: 6px 0 0; }
    .found { color: var(--warn); }`,
})
export class DeploymentTreePage {
  readonly env = input.required<string>();
  readonly app = input.required<string>();
  readonly tab = input<string>();
  /** The environment to compare with on the tab „Compare“. */
  readonly with = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly iconView = load(() => 'icons', () => this.api.deploymentIcons());
  /** The icons of the kinds of resources, shown inline so that they follow the theme. */
  private readonly iconMap = computed(() => {
    const result = new Map<string, SafeHtml>();
    // the icons are generated by dddlens at build time from checked sources; they hold no script
    Object.entries(this.iconView.value()?.icons ?? {}).forEach(([kind, icon]) => result.set(kind,
      this.sanitizer.bypassSecurityTrustHtml(icon.small)));
    return result;
  });
  protected readonly tabs: { id: string; label: TextKey }[] = [{ id: 'resources', label: 'ops.resources' },
    { id: 'properties', label: 'ops.properties' }, { id: 'reachability', label: 'ops.reachability' },
    { id: 'compare', label: 'ops.compare' }];
  protected readonly view = load(() => [this.env(), this.app()] as const,
    ([env, app]) => this.api.deploymentTree(env, app));
  protected readonly shownTab = computed(() => this.tabs.some((entry) => entry.id === this.tab()) ? this.tab()!
    : 'resources');
  protected readonly picked = signal<TreeCard | undefined>(undefined);
  protected readonly detail = signal<DeploymentResourceView | undefined>(undefined);
  private readonly runs = inject(Runs);
  protected readonly fetching = signal(false);
  protected readonly fetched = signal<{ ok: boolean; text: string; detail?: string } | undefined>(undefined);

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('ops.title'), link: ['/deployment'] },
      { label: this.app() + ' · ' + this.env(), link: ['/deployment', this.env(), this.app()] }], 'ops.helpTree',
      this.view.value()?.files ?? []));
    effect(() => {
      this.env();
      this.app();
      this.picked.set(undefined);
    });
  }

  /** The address of the application in an environment, keeping the tab. */
  protected link(environment: string, tab: string = this.shownTab()): string[] {
    return tab === 'resources' ? ['/deployment', environment, this.app()]
      : ['/deployment', environment, this.app(), tab];
  }

  protected icon(kind: string): SafeHtml | undefined {
    return this.iconMap().get(kind) ?? this.iconMap().get('Resource');
  }

  /** A name that may break after its slashes, so that paths of files wrap between their folders. */
  protected breakable(name: string): string {
    return name.replaceAll('/', '/​');
  }

  protected group(group: string): string {
    return this.i18n.t(('ops.' + group) as TextKey) ?? group;
  }

  /**
   * The dependencies the charts of the delivery were rendered without, from the line of the chart card that names
   * them; empty if none is missing.
   */
  protected missingDependencies(sources: TreeCard[]): string {
    return this.missingCharts(sources)
      .flatMap((card) => card.lines.map((line) => /^without (.+) \(not in charts\/\)$/.exec(line)?.[1])
        .filter((named): named is string => !!named))
      .join(', ');
  }

  /** The chart cards rendered without some of their dependencies, with the place of the chart. */
  protected missingCharts(sources: TreeCard[]): TreeCard[] {
    return sources.filter((card) => card.kind === 'Chart' && card.findings.includes('chart-dependency-missing'));
  }

  /** Fetches the dependencies of a chart into its copy, as helm dependency build does. */
  protected fetchDependencies(card: TreeCard): void {
    if (!card.source) {
      return;
    }
    const path = card.source.path.replace(/\/?Chart\.yaml$/, '') || '.';
    this.fetching.set(true);
    this.fetched.set(undefined);
    this.api.fetchChartDependencies(card.source.repository, card.source.ref, path).then((result) => {
      this.fetching.set(false);
      this.fetched.set(result.outcome === 'BUILT'
        ? { ok: true, text: this.i18n.t('ops.dependenciesBuilt').replace('{0}', card.name) }
        : { ok: false, text: this.i18n.t(('ops.dependencies.' + result.outcome) as TextKey), detail: result.message });
    }, (error: unknown) => {
      this.fetching.set(false);
      this.fetched.set({ ok: false, text: problemOf(error).detail });
    });
  }

  /** Starts a run of all applications without builds, so that the tree shows the fetched charts. */
  protected rerun(): void {
    this.fetched.set(undefined);
    this.api.startRun([], false, null, false).then((run) => this.runs.follow(run),
      (error: unknown) => this.fetched.set({ ok: false, text: problemOf(error).detail }));
  }

  protected labels(detail: DeploymentResourceView): string[] {
    return Object.entries(detail.labels ?? {}).map(([key, value]) => key + '=' + value).sort();
  }

  /** Shows a card; a resource is loaded with its meaning, source and findings. */
  protected pick(card: TreeCard): void {
    this.picked.set(card);
    this.detail.set(undefined);
    const parts = card.id.split('/');
    if (parts.length === 3) {
      this.api.deploymentResource(this.env(), this.app(), parts[0], parts[1], parts[2]).then(
        (resource) => {
          if (this.picked()?.id === card.id) {
            this.detail.set(resource);
          }
        }, () => this.detail.set(undefined));
    }
  }
}
