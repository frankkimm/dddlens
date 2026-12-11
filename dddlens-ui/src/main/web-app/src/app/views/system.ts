import { Component, ElementRef as DomRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Preferences } from '../core/preferences';
import type { FileLink } from '../core/api/types';
import { Graph } from '../ui/graph';
import { Page } from '../core/page';
import { routeOf } from '../core/routes';
import { ProblemNote } from '../ui/problem-note';
import { MarkTag } from '../ui/mark';
import { RefLink } from '../ui/ref-link';
import { CountPipe, WhenPipe } from '../ui/format';
import { StateTag } from '../ui/state-tag';

/** The system: applications, callers, external systems and relations. */
@Component({
  selector: 'dl-system',
  imports: [RouterLink, RefLink, StateTag, ProblemNote, WhenPipe, CountPipe, MarkTag, Graph],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('system') }}</h1>
          <p class="sub">{{ v.applications.length }} {{ i18n.t('applications') }} · {{ v.externals.length }} {{ i18n.t('externals') }}
            · <a [routerLink]="['/contract-channels']">{{ i18n.t('contractChannels') }}</a></p>
        </section>
        @if (v.nodes.length > 0) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('systemDrawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="i18n.t('systemDrawing')" />
          </section>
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
                <span class="head"><b>{{ card.ref.label }}</b><dl-mark [ref]="card.ref" /><dl-state-tag [state]="card.state" />@if (card.pending) { <span class="tag new">{{ i18n.t('openChangesTag') }}</span> }</span>
                <small>{{ card.version }}@if (card.revision) { · {{ i18n.t('revision') }} {{ card.revision }} }@if (card.lastRun) { · {{ i18n.t('lastRun') }} {{ card.lastRun | when }} }</small>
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
                @if (relation.contractChannel) { <span class="sub">·</span> <dl-ref [ref]="relation.contractChannel" /> }</span>
              @if (relation.source) { <span class="chip">{{ i18n.name(relation.source) }}</span> }
            </div>
          }
        </section>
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
      <div class="skeleton" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .lanes { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; align-items: start; }
    .lanes section { display: flex; flex-direction: column; gap: 8px; }
    .lane-title, .h3 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 4px; font-weight: 600; }
    .appcard { gap: 6px; padding: 12px; }
    .head { display: flex; justify-content: space-between; gap: 8px; align-items: center; }
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 8px; }
    .bar .h3 { margin: 0; }
    .tabs, .actions { display: flex; gap: 6px; flex-wrap: wrap; }
    .tabs [aria-selected="true"] { background: var(--accent); color: var(--on-accent); border-color: var(--accent); }
    .picture { overflow: auto; background: #ffffff; border-radius: var(--radius-box); padding: 8px; }
    .picture img { display: block; max-width: none; }
    .pictures:fullscreen { overflow: auto; border-radius: 0; }`,
})
export class SystemView {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => 0, () => this.api.system());
  protected readonly link = routeOf;
  private readonly preferences = inject(Preferences);
  private readonly pictureFrame = viewChild<DomRef<HTMLElement>>('pictureFrame');
  /** The diagram tab chosen by the user; the first one until then. */
  protected readonly tab = signal<string | null>(null);
  private readonly form = computed(() => this.preferences.imageForm());

  /** The two diagrams of the documentation: the components and the context map. */
  protected diagrams(files: FileLink[]): FileLink[] {
    return files.filter((file) => file.label === 'system-components' || file.label === 'system-context-map');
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
