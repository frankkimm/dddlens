import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { CountPipe, NamePipe, WhenPipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { StateTag } from '../ui/state-tag';
import { Graph } from '../ui/graph';
import { CatalogEntry } from './catalog-entry';

/** One application: parts, modules, use cases, interfaces, tables and findings. */
@Component({
  selector: 'dl-application',
  imports: [RouterLink, RefLink, StateTag, ProblemNote, NamePipe, WhenPipe, CountPipe, Graph, CatalogEntry],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card head">
          <div>
            <h1 class="title">{{ v.card.ref.label }} <dl-state-tag [state]="v.card.state" />
              @if (v.card.quick) { <a class="tag new" [routerLink]="['/app', app(), 'changes']">{{ i18n.t('quickTag') }}</a> }
              @if (v.card.pending) { <a class="tag new" [routerLink]="['/app', app(), 'changes']">{{ i18n.t('openChangesTag') }}</a> }</h1>
            <p class="sub">{{ v.card.version }}@if (v.card.revision) { · {{ i18n.t('revision') }} {{ v.card.revision }} }@if (v.card.lastRun) { · {{ i18n.t('lastRun') }} {{ v.card.lastRun | when }} }</p>
          </div>
          @if (v.card.metrics; as m) {
            <div class="head-right">
              <span class="metrics">
                <span><b>{{ m.types }}</b>{{ i18n.t('types') }}</span>
                <span><b>{{ m.withoutRole }}</b>{{ i18n.t('withoutRole') }}</span>
                <span><b>{{ m.findings }}</b>{{ i18n.t('findings') }}</span>
                <span><b>{{ m.useCases }}</b>{{ i18n.t('useCases') }}</span>
                @if (m.lines !== null) {
                  <span><b>{{ m.files | count }}</b>{{ i18n.t('sourceFiles') }}</span>
                  <span><b>{{ m.lines | count }}</b>{{ i18n.t('linesOfCode') }}</span>
                }
              </span>
              <a class="btn small primary" [routerLink]="['/app', app(), 'architecture']">{{ i18n.t('architecturePage') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'types']">{{ i18n.t('allTypes') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'channels']">{{ i18n.t('channelsPage') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'processes']">{{ i18n.t('processes') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'rules']">{{ i18n.t('rulesAndParts') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'changes']">{{ i18n.t('pendingChanges') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'history']">{{ i18n.t('history') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'compare-states']">{{ i18n.t('compareCodeStates') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'files']">{{ i18n.t('filesTitle') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'export' }">{{ i18n.t('modelExport') }}</a>
              <a class="btn small" [routerLink]="['/app', app(), 'analysis']">{{ i18n.t('analysis') }}</a>
            </div>
          }
        </section>

        @if (v.card.quick) {
          <p class="note info">{{ i18n.t('quickNote') }} <a [routerLink]="['/app', app(), 'changes']">{{ i18n.t('showPendingChanges') }}</a></p>
        } @else if (v.card.pending) {
          <p class="note info">{{ i18n.t('openChangesNote') }} <a [routerLink]="['/app', app(), 'changes']">{{ i18n.t('showPendingChanges') }}</a></p>
        }
        @if (v.card.state === 'RUN_FAILED') {
          <div class="note error" role="alert">
            <span><b>{{ i18n.t('runFailed') }} {{ v.card.failureStage | name }}:</b> {{ v.card.failureMessage }}
              <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'report', find: '| ERROR |' }">{{ i18n.t('openReport') }}</a>
              @if (v.card.metrics) { {{ i18n.t('showsLastSuccess') }} }</span>
          </div>
        }
        @if (v.card.state === 'NEVER_RUN') {
          <section class="card empty"><h2>{{ i18n.t('stateNeverRun') }}</h2><p class="sub">{{ i18n.t('neverRun') }}</p></section>
        }
        @if (v.card.state === 'EXPORT_MISSING') {
          <section class="card empty"><h2>{{ i18n.t('stateExportMissing') }}</h2><p class="sub">{{ i18n.t('exportMissing') }}</p></section>
        }

        @if (deployment.value(); as ops) { <dl-catalog-entry [app]="app()" [entries]="ops.catalog" /> }

        @if (v.card.metrics) {
          <section class="card" aria-labelledby="aggregates">
            <h2 id="aggregates" class="h3">{{ i18n.t('aggregates') }}</h2>
            @if (v.aggregateNodes.length > 0) {
              <dl-graph [nodes]="v.aggregateNodes" [edges]="v.aggregateEdges" [label]="i18n.t('aggregatesDrawing')" />
            }
            <ul class="aggregates">
              @for (row of v.aggregates; track row.ref.id) {
                <li>
                  <div class="row">
                    <span class="row-left"><dl-ref [ref]="row.ref" />@if (row.part) { <span class="sub">· {{ row.part.label }}</span> }</span>
                    <span class="row-left">
                      <span class="chip">{{ count('writingUseCases', row.writing) }}</span>
                      <span class="chip">{{ count('readingUseCases', row.reading) }}</span>
                      @if (row.repository) { <span class="sub">{{ i18n.t('repository') }} <dl-ref [ref]="row.repository" /></span> }
                      @if (row.members.length > 0) {
                        <button type="button" class="btn small" [attr.aria-expanded]="open().has(row.ref.id)"
                          [attr.aria-controls]="'members-' + $index" [attr.aria-label]="membersOf(row.ref.label)"
                          (click)="toggle(row.ref.id)">{{ i18n.t('members') }} ({{ row.members.length }})</button>
                      }
                    </span>
                  </div>
                  @if (open().has(row.ref.id)) {
                    <ul class="members" [id]="'members-' + $index">
                      @for (member of row.members; track member.ref.id) {
                        <li class="row"><span class="row-left"><dl-ref [ref]="member.ref" /><span class="sub">← {{ member.of.label }}</span></span>
                          <span class="chip">{{ member.role ?? i18n.t('typeWithoutRole') }}</span></li>
                      }
                    </ul>
                  }
                </li>
              } @empty { <li class="sub">{{ i18n.t('noAggregates') }}</li> }
            </ul>
          </section>

          <div class="grid2">
            <section class="card">
              <h2 class="h3">{{ i18n.t('parts') }}</h2>
              @for (part of v.parts; track part.ref.id) {
                <div class="row"><dl-ref [ref]="part.ref" /><span class="sub">{{ part.types }} {{ i18n.t('types') }} · {{ part.useCases }} {{ i18n.t('useCases') }}</span></div>
              } @empty { <p class="sub">{{ i18n.t('noParts') }}</p> }
            </section>
            <section class="card">
              <h2 class="h3">{{ i18n.t('modules') }}</h2>
              @for (module of v.modules; track module.name) {
                <div class="row"><span>{{ module.name }}</span><span class="chip">{{ module.analysed ? (module.layer | name) : '–' }}</span></div>
              } @empty { <p class="sub">–</p> }
            </section>
          </div>

          <section class="card">
            <h2 class="h3">{{ i18n.t('useCases') }}</h2>
            @for (row of v.useCases; track row.ref.id) {
              <div class="row">
                <span class="row-left"><dl-ref [ref]="row.ref" />@if (row.part) { <span class="sub">· {{ row.part.label }}</span> }</span>
                <span class="row-left">
                  @if (row.openEnds > 0) { <span class="tag warn">{{ row.openEnds }} {{ i18n.t('openEnds').toUpperCase() }}</span> }
                  <span class="chip">{{ row.kind | name }}</span>
                  @if (row.callers.length > 0) { <span class="sub">{{ row.callers.join(', ') }}</span> }
                </span>
              </div>
            } @empty { <p class="sub">–</p> }
          </section>

          <div class="grid2">
            <section class="card">
              <h2 class="h3">{{ i18n.t('interfaces') }}</h2>
              @for (row of v.interfaces; track row.ref.id) {
                <div class="row">
                  <span class="row-left"><span class="chip">{{ row.offered ? i18n.t('offered') : i18n.t('used') }}</span><dl-ref [ref]="row.ref" /></span>
                  @if (row.other) { <span class="sub">→ <dl-ref [ref]="row.other" [from]="app()" /></span> }
                </div>
              } @empty { <p class="sub">–</p> }
              @if (v.specifications.length > 0) {
                <h2 class="h3 spaced">{{ i18n.t('specifications') }}</h2>
                @for (spec of v.specifications; track spec.ref.id) {
                  <div class="row">
                    <span class="row-left"><dl-ref [ref]="spec.ref" /><span class="sub">· {{ spec.operations }} {{ i18n.t('operations') }}</span></span>
                    <span class="sub">← @for (consumer of spec.consumers; track consumer.id; let last = $last) { <dl-ref [ref]="consumer" />@if (!last) {, } }</span>
                  </div>
                }
              }
            </section>
            <section class="card">
              <h2 class="h3">{{ i18n.t('tables') }}</h2>
              @for (row of v.tables; track row.ref.id) {
                <div class="row"><dl-ref [ref]="row.ref" /><span class="sub">{{ row.useCases }} {{ i18n.t('useCases') }}</span></div>
              } @empty { <p class="sub">{{ i18n.t('noTables') }}</p> }
            </section>
          </div>

          @if (operations(); as row) {
            <section class="card" aria-labelledby="operations">
              <h2 id="operations" class="h3">{{ i18n.t('ops.title') }}</h2>
              @for (cell of row.cells; track $index) {
                @if (cell) {
                  <div class="row">
                    <a [routerLink]="['/deployment', cell.environment, app()]">{{ cell.environment }}</a>
                    <span class="sub mono">{{ cell.charts.join(', ') }}@if (cell.images.length > 0) { · {{ cell.images.join(', ') }} }</span>
                  </div>
                }
              }
            </section>
          }

          <section class="card">
            <h2 class="h3">{{ i18n.t('findings') }}</h2>
            @for (finding of v.findings; track $index) {
              <div class="row">
                <span class="row-left"><span class="tag" [class.del]="finding.severity === 'ERROR'" [class.warn]="finding.severity !== 'ERROR'">{{ finding.code }}</span> {{ finding.message }}</span>
                @if (finding.type) { <dl-ref [ref]="finding.type" /> }
              </div>
            } @empty { <p class="sub">{{ i18n.t('noFindings') }}</p> }
          </section>
        }

        @if (v.card.metrics; as m) {
          @if (m.largest.length > 0) {
            <section class="card" aria-labelledby="largest">
              <h2 id="largest" class="h3">{{ i18n.t('largestClasses') }}</h2>
              <p class="sub">{{ i18n.t('largestClassesIntro') }}</p>
              @for (type of m.largest; track type.ref.id) {
                <div class="row"><dl-ref [ref]="type.ref" /><span class="sub">{{ type.lines | count }} {{ i18n.t('linesOfCode') }}</span></div>
              }
            </section>
          }
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .head { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; align-items: flex-start; }
    .head-right { display: flex; gap: 16px; align-items: center; flex-wrap: wrap; }
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .h3 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .spaced { margin-top: 14px; }
    .empty { text-align: center; padding: 32px 16px; }
    .aggregates, .members { list-style: none; margin: 0; padding: 0; }
    .aggregates { margin-top: 8px; }
    .members { margin: 0 0 8px 18px; border-left: 2px solid var(--line); padding-left: 10px; }`,
})
export class ApplicationView {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.app(), (app) => this.api.application(app));
  protected readonly deployment = load(() => 'all', () => this.api.deployment(true));
  /** The deliveries of the application per environment; none without deliveries in the workspace. */
  protected readonly operations = computed(() => this.deployment.value()?.rows
    .find((row) => row.application.id === this.app()));
  /** Aggregates whose members are shown. */
  protected readonly open = signal<ReadonlySet<string>>(new Set());

  protected toggle(id: string): void {
    const open = new Set(this.open());
    if (!open.delete(id)) {
      open.add(id);
    }
    this.open.set(open);
  }

  protected count(key: 'writingUseCases' | 'readingUseCases', n: number): string {
    return this.i18n.t(key).replace('{n}', String(n));
  }

  protected membersOf(name: string): string {
    return this.i18n.t('showMembers').replace('{name}', name);
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set(appCrumbs(this.i18n.t('system'), this.app()), 'helpApp', this.view.value()?.files ?? []));
  }
}
