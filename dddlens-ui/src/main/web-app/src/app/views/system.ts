import { NgTemplateOutlet } from '@angular/common';
import { Component, ElementRef as DomRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Preferences } from '../core/preferences';
import type { FileLink, MeshRow, SystemFindingRow } from '../core/api/types';
import { Graph, type GraphEdge } from '../ui/graph';
import { Page } from '../core/page';
import { routeOf } from '../core/routes';
import { ProblemNote } from '../ui/problem-note';
import { MarkTag } from '../ui/mark';
import { RefLink } from '../ui/ref-link';
import { CountPipe, WhenPipe } from '../ui/format';
import { StateTag } from '../ui/state-tag';

/** Texts of the lines of the process map the server names by their kind; a message keeps its name. */
const PROCESS_EDGE_LABELS: Record<string, TextKey> = { call: 'processMapStarts', performs: 'processMapPerforms', calls: 'processMapCalls' };

/** The system: applications, callers, external systems and relations. */
@Component({
  selector: 'dl-system',
  imports: [NgTemplateOutlet, RouterLink, RefLink, StateTag, ProblemNote, WhenPipe, CountPipe, MarkTag, Graph],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('system') }}</h1>
          <p class="sub">{{ v.applications.length }} {{ i18n.t('applications') }} · {{ v.externals.length }} {{ i18n.t('externals') }}
            · <a [routerLink]="['/contract-channels']">{{ i18n.t('contractChannels') }}</a></p>
          @if (v.outdated) {
            <p class="note warn outdated" role="status">{{ i18n.t('systemOutdated') }} <code>{{ v.outdated }}</code></p>
          }
        </section>
        @if (v.nodes.length > 0) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('systemDrawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="edges()" [label]="i18n.t('systemDrawing')" />
            @if (v.systems.length > 0) {
              <div class="system-legend" role="list" [attr.aria-label]="i18n.t('systemLegend')">
                @for (entry of v.systems; track entry.name) {
                  <span class="system-entry" role="listitem">
                    @if (entry.color) {
                      <span class="swatch" [style.--system-color]="entry.color" aria-hidden="true"></span>{{ entry.title }}
                      <span class="muted">({{ entry.origin === 'catalog' ? i18n.t('systemFromCatalog') : i18n.t('systemFromWorkspace') }})</span>
                    } @else {
                      <span class="swatch none" aria-hidden="true"></span>{{ i18n.t('withoutSystem') }}
                    }
                  </span>
                }
              </div>
              <p class="muted small">{{ i18n.t('systemLegendNote') }}</p>
            }
          </section>
        }
        @if (processMap.value(); as map) {
          @if (map.processes.length > 0) {
            <section class="card" aria-labelledby="process-map">
              <h2 id="process-map" class="h3"><a routerLink="/processes">{{ i18n.t('processMap') }}</a></h2>
              <dl-graph [nodes]="map.nodes" [edges]="processEdges()" [label]="i18n.t('processMap')" direction="RIGHT" />
            </section>
          }
        }
        @if (diagrams(v.files); as pictures) {
          @if (pictures.length > 0) {
            <section class="card pictures" #pictureFrame aria-labelledby="diagrams">
              <div class="bar">
                <h2 id="diagrams" class="h3">{{ i18n.t('systemDiagrams') }}</h2>
                <div class="tabs" role="tablist" [attr.aria-label]="i18n.t('systemDiagrams')">
                  @for (picture of pictures; track picture.label) {
                    <button type="button" role="tab" class="btn small" [id]="'tab-' + picture.label"
                      [attr.aria-selected]="picture.label === shown(pictures).label" [attr.aria-controls]="'panel-diagram'"
                      (click)="tab.set(picture.label)">{{ pictureName(picture) }}</button>
                  }
                </div>
                <span class="actions">
                  <button class="btn small" type="button" (click)="fullscreen()">{{ i18n.t('fullscreen') }}</button>
                  @if (source(shown(pictures)); as file) {
                    <a class="btn small" [href]="url(file)" target="_blank" rel="noopener">{{ i18n.t('openInTab') }}</a>
                  }
                </span>
              </div>
              <div id="panel-diagram" class="picture" role="tabpanel" tabindex="0" [attr.aria-labelledby]="'tab-' + shown(pictures).label">
                @if (source(shown(pictures)); as file) {
                  <img [src]="url(file)" [alt]="pictureName(shown(pictures))">
                }
              </div>
            </section>
          }
        }
        <div class="lanes">
          <section aria-labelledby="callers">
            <h2 id="callers" class="lane-title">{{ i18n.t('callers') }}</h2>
            @for (caller of v.callers; track caller.ref.id) {
              <a class="box ext" [routerLink]="link(caller.ref)">
                <span>{{ caller.ref.label }} <dl-mark [ref]="caller.ref" /></span><small>{{ caller.description ?? i18n.t('outside') }}</small>
              </a>
            }
          </section>
          <section aria-labelledby="apps">
            <h2 id="apps" class="lane-title">{{ i18n.t('applications') }}</h2>
            @for (card of v.applications; track card.ref.id) {
              <a class="box appcard" [routerLink]="['/app', card.ref.id]">
                <span class="head"><b>{{ card.ref.label }}</b><dl-mark [ref]="card.ref" /><dl-state-tag [state]="card.state" />@if (card.pending) { <span class="tag new">{{ i18n.t('openChangesTag') }}</span> }@if (outside().get(card.ref.id); as hosts) { <span class="tag outside" [attr.title]="hosts" [class.warn]="exposed().has(card.ref.id)">{{ i18n.t('ops.fromOutside') }}</span> }</span>
                <small>{{ card.version }}@if (card.revision) { · {{ i18n.t('revision') }} {{ card.revision }} }@if (card.lastRun) { · {{ i18n.t('lastRun') }} {{ card.lastRun | when }} }</small>
                @if (catalog().get(card.ref.id); as entry) { <small class="catalog">{{ i18n.t('ops.catalog') }}: {{ [entry.system, entry.owner, entry.lifecycle].filter(present).join(' · ') || entry.name }}</small> }
                @if (card.metrics; as m) {
                  <span class="metrics">
                    <span><b>{{ m.types }}</b>{{ i18n.t('types') }}</span>
                    <span><b>{{ m.withoutRole }}</b>{{ i18n.t('withoutRole') }}</span>
                    <span><b>{{ m.findings }}</b>{{ i18n.t('findings') }}</span>
                    @if (m.lines !== null) {
                      <span><b>{{ m.files | count }}</b>{{ i18n.t('sourceFiles') }}</span>
                      <span><b>{{ m.lines | count }}</b>{{ i18n.t('linesOfCode') }}</span>
                    }
                  </span>
                }
              </a>
            }
          </section>
          <section aria-labelledby="externals">
            <h2 id="externals" class="lane-title">{{ i18n.t('externals') }}</h2>
            @for (external of v.externals; track external.ref.id) {
              <a class="box ext" [routerLink]="link(external.ref)">
                <span>{{ external.ref.label }} <dl-mark [ref]="external.ref" /> @if (external.planned) { <span class="tag warn">{{ i18n.t('planned').toUpperCase() }}</span> }</span>
                @if (external.description) { <small>{{ external.description }}</small> }
              </a>
            }
          </section>
        </div>
        <section class="card">
          <h2 class="h3">{{ i18n.t('relations') }}</h2>
          @for (relation of v.relations; track $index) {
            <div class="row">
              <span class="row-left"><dl-ref [ref]="relation.from" /> → <dl-ref [ref]="relation.to" />
                @if (relation.via) { <span class="sub">· {{ relation.via }}</span> }
                @if (relation.contractChannel) { <span class="sub">·</span> <dl-ref [ref]="relation.contractChannel" /> }
                @if (relation.specification) { <span class="sub">·</span> <dl-ref [ref]="relation.specification" /> }</span>
              @if (relation.source) { <span class="chip">{{ i18n.name(relation.source) }}</span> }
            </div>
          }
        </section>
        @if (v.findings.length > 0 || v.deliveryFindings.length > 0) {
          <section class="card" aria-labelledby="system-findings">
            <h2 id="system-findings" class="h3">{{ i18n.t('findings') }}</h2>
            @if (v.findings.length > 0) {
              <ng-container *ngTemplateOutlet="findingTable; context: { $implicit: v.findings, label: i18n.t('systemFindingsTable') }" />
            }
            @if (v.deliveryFindings.length > 0) {
              <details class="delivery">
                <summary>{{ i18n.t('deliveryFindings') }} <span class="chip">{{ v.deliveryFindings.length }}</span></summary>
                <p class="sub">{{ i18n.t('deliveryFindingsHelp') }} <a routerLink="/deployment">{{ i18n.t('ops.title') }}</a></p>
                <ng-container *ngTemplateOutlet="findingTable; context: { $implicit: v.deliveryFindings, label: i18n.t('deliveryFindings') }" />
              </details>
            }
          </section>
        }
        <ng-template #findingTable let-rows let-label="label">
          <div class="scroll" tabindex="0" role="region" [attr.aria-label]="label">
            <table class="table findings">
              <thead><tr>
                <th scope="col">{{ i18n.t('findingSeverity') }}</th>
                <th scope="col">{{ i18n.t('findingCategory') }}</th>
                <th scope="col">{{ i18n.t('findingParticipant') }}</th>
                <th scope="col">{{ i18n.t('findingSubject') }}</th>
                <th scope="col">{{ i18n.t('findingMessage') }}</th>
              </tr></thead>
              <tbody>
                @for (finding of asFindings(rows); track $index) {
                  <tr>
                    <td><span class="tag" [class.del]="finding.severity === 'error'" [class.warn]="finding.severity === 'warning'">{{ finding.severity }}</span></td>
                    <td class="mono">{{ finding.category }}</td>
                    <td>@if (finding.participant) { <dl-ref [ref]="finding.participant" /> }</td>
                    <td>{{ finding.subject }}</td>
                    <td>{{ finding.message }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </ng-template>
        @if (mesh.value(); as net) {
          @if (net.rows.length > 0 || net.findings.length > 0) {
            <section class="card">
              <h2 class="h3">{{ i18n.t('ops.mesh') }}</h2>
              <p class="sub">{{ i18n.t('ops.helpMesh') }}</p>
              @if (net.rows.length > 0) {
                <div class="scroll" tabindex="0" role="region" [attr.aria-label]="i18n.t('ops.mesh')">
                  <table class="table">
                    <thead><tr>
                      <th scope="col">{{ i18n.t('ops.meshFrom') }}</th>
                      <th scope="col">{{ i18n.t('ops.meshTo') }}</th>
                      <th scope="col">{{ i18n.t('ops.environment') }}</th>
                      <th scope="col">{{ i18n.t('ops.meshKind') }}</th>
                      <th scope="col">{{ i18n.t('ops.meshRule') }}</th>
                      <th scope="col">{{ i18n.t('ops.meshResource') }}</th>
                    </tr></thead>
                    <tbody>
                      @for (row of net.rows; track $index) {
                        <tr>
                          <td>{{ row.from }}</td>
                          <td>{{ row.to }}</td>
                          <td><a [routerLink]="['/deployment', row.environment, row.from]">{{ row.environment }}</a></td>
                          <td>{{ kind(row) }}</td>
                          <td>{{ row.text }}</td>
                          <td class="mono">{{ row.resource }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              }
              @if (net.findings.length > 0) {
                <ul class="found">@for (finding of net.findings; track $index) { <li><span class="mono">{{ finding.code }}</span> {{ finding.message }}</li> }</ul>
              }
            </section>
          }
        }
        @if (v.specifications.length > 0) {
          <section class="card">
            <h2 class="h3">{{ i18n.t('specifications') }}</h2>
            @for (spec of v.specifications; track spec.ref.id) {
              <div class="row">
                <span class="row-left"><dl-ref [ref]="spec.ref" />
                  <span class="sub">· {{ spec.operations }} {{ i18n.t('operations') }}</span></span>
                <span class="sub">@if (spec.provider) { <dl-ref [ref]="spec.provider" /> } @else { {{ i18n.t('noProvider') }} }
                  ← @for (consumer of spec.consumers; track consumer.id; let last = $last) { <dl-ref [ref]="consumer" />@if (!last) {, } }</span>
              </div>
            }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .system-legend { display: flex; flex-wrap: wrap; gap: 6px 16px; margin-top: 10px; font-size: 13px; }
    .system-entry { display: inline-flex; align-items: center; gap: 6px; }
    .swatch { display: inline-block; width: 18px; height: 12px; border: 3px solid var(--system-color); border-radius: 3px; background: var(--surface); }
    :host-context([data-theme='dark']) .swatch { border-color: color-mix(in srgb, var(--system-color) 55%, white); }
    @media (prefers-color-scheme: dark) { :host-context(html:not([data-theme='light'])) .swatch { border-color: color-mix(in srgb, var(--system-color) 55%, white); } }
    .swatch.none { border: 1px solid var(--line); }
    .small { font-size: 12px; margin-top: 4px; }
    .lanes { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; align-items: start; }
    .lanes section { display: flex; flex-direction: column; gap: 8px; }
    .lane-title, .h3 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 4px; font-weight: 600; }
    .appcard { gap: 6px; padding: 12px; }
    .tag.outside { border-color: var(--accent); color: var(--accent-text); }
    .tag.outside.warn { border-color: var(--warn); color: var(--warn); }
    .head { display: flex; justify-content: space-between; gap: 8px; align-items: center; }
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 8px; }
    .bar .h3 { margin: 0; }
    .tabs, .actions { display: flex; gap: 6px; flex-wrap: wrap; }
    .tabs [aria-selected="true"] { background: var(--accent); color: var(--on-accent); border-color: var(--accent); }
    .scroll { overflow-x: auto; }
    .table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .table th, .table td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--line); vertical-align: top; }
    .table thead th { color: var(--muted); font-weight: 500; }
    .found { color: var(--warn); }
    .delivery { margin-top: 8px; }
    .delivery summary { cursor: pointer; }
    .picture { overflow: auto; background: #ffffff; border-radius: var(--radius-box); padding: 8px; }
    .picture img { display: block; max-width: none; }
    .pictures:fullscreen { overflow: auto; border-radius: 0; }`,
})
export class SystemView {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => 0, () => this.api.system());
  /** The process map; the section stays out without processes. */
  protected readonly processMap = load(() => 0, () => this.api.processMap(true));
  protected readonly processEdges = computed(() => (this.processMap.value()?.edges ?? []).map((edge) => {
    const key = edge.label ? PROCESS_EDGE_LABELS[edge.label] : undefined;
    return key ? { ...edge, label: this.i18n.t(key) } : edge;
  }));
  private readonly reach = load(() => 0, () => this.api.allReachability(true));
  protected readonly mesh = load(() => 0, () => this.api.mesh(true));
  private readonly operations = load(() => 0, () => this.api.deployment(true));
  /** Per application its entry of the software catalogue. */
  protected readonly catalog = computed(() => new Map((this.operations.value()?.catalog ?? [])
    .filter((row) => row.kind === 'component' && row.application).map((row) => [row.application?.id ?? '', row])));
  protected readonly present = (text: string | null): boolean => !!text;
  /** The lines of the drawing with the rules of network and mesh at their connections. */
  protected readonly edges = computed<GraphEdge[]>(() => {
    const rows = this.mesh.value()?.rows ?? [];
    const environments = new Set(rows.map((row) => row.environment));
    return (this.view.value()?.edges ?? []).map((edge) => {
      const texts = new Map<string, Set<string>>();
      rows.filter((row) => row.from === edge.from && row.to === edge.to && row.text
        && (row.kind === 'CONNECTION' || row.kind === 'EXTERNAL'))
        .forEach((row) => texts.set(row.text, (texts.get(row.text) ?? new Set()).add(row.environment)));
      const mesh = [...texts].map(([text, where]) => where.size === environments.size ? text
        : `${[...where].sort().join(', ')}: ${text}`).sort();
      return mesh.length > 0 ? { ...edge, mesh } : edge;
    });
  });
  /** Per application reachable from outside the hosts and paths of its accesses. */
  protected readonly outside = computed(() => {
    const result = new Map<string, string>();
    for (const row of this.reach.value()?.rows ?? []) {
      const here = `${row.environment}: ${row.hosts.join(', ')}${row.path}`;
      const before = result.get(row.application.id);
      result.set(row.application.id, before ? `${before}\n${here}` : here);
    }
    return result;
  });
  /** The applications whose management endpoints are reachable from outside. */
  protected readonly exposed = computed(() => new Set((this.reach.value()?.rows ?? [])
    .filter((row) => row.management).map((row) => row.application.id)));
  protected readonly link = routeOf;

  /** The rows handed to the table of findings, typed for the template. */
  protected asFindings(rows: SystemFindingRow[]): SystemFindingRow[] {
    return rows;
  }

  protected kind(row: MeshRow): string {
    return this.i18n.t(`ops.mesh.${row.kind}`);
  }
  private readonly preferences = inject(Preferences);
  private readonly pictureFrame = viewChild<DomRef<HTMLElement>>('pictureFrame');
  /** The diagram tab chosen by the user; the first one until then. */
  protected readonly tab = signal<string | null>(null);
  private readonly form = computed(() => this.preferences.imageForm());

  /** The two diagrams of the documentation: the components and the context map. */
  protected diagrams(files: FileLink[]): FileLink[] {
    return files.filter((file) => file.label === 'system-components' || file.label === 'system-context-map'
      || file.label === 'system-process-map');
  }

  protected shown(pictures: FileLink[]): FileLink {
    return pictures.find((picture) => picture.label === this.tab()) ?? pictures[0];
  }

  /** The image in the chosen form, or the other one if only that was written. */
  protected source(picture: FileLink): string | null {
    return (this.form() === 'plantuml' ? picture.plantUml ?? picture.path : picture.path ?? picture.plantUml) ?? null;
  }

  protected pictureName(picture: FileLink): string {
    return this.i18n.t(picture.label === 'system-components' ? 'systemComponents' : 'systemContextMap');
  }

  protected url(file: string): string {
    return this.api.fileUrl(file);
  }

  protected fullscreen(): void {
    this.pictureFrame()?.nativeElement.requestFullscreen?.().catch(() => undefined);
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] }], 'helpSystem',
      this.view.value()?.files ?? []));
  }
}
