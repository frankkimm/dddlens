import { RouterLink } from '@angular/router';
import { Component, computed, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { NamePipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { Diagrams } from '../ui/diagrams';
import { Graph } from '../ui/graph';
import { RefLink } from '../ui/ref-link';

/** A part drawn with its aggregates, use cases and neighbours; every box leads to its view. */
@Component({
  selector: 'dl-part',
  imports: [RouterLink, RefLink, ProblemNote, NamePipe, Graph, Diagrams],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ v.kind | name }}</span>
            @if (v.classification) { <span class="chip">{{ v.classification }}</span> }</h1>
          @if (v.description) { <p class="sub">{{ v.description }}</p> }
          <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'export', find: v.ref.label }">
            {{ i18n.t('showInExport') }}</a>
          <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration', at: 'part:' + v.ref.label }">
            {{ i18n.t('inFile') }}</a>
        </section>
        <section class="card">
          <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="v.ref.label" />
        </section>
        <dl-diagrams [files]="v.files" />
        <div class="grid2">
          <section class="card">
            <h2 class="h3">{{ i18n.t('useCases') }}</h2>
            @for (row of v.useCases; track row.ref.id) {
              <div class="row"><dl-ref [ref]="row.ref" /><span class="chip">{{ row.kind | name }}</span></div>
            } @empty { <p class="sub">–</p> }
          </section>
          <section class="card">
            <h2 class="h3">{{ i18n.t('usesParts') }}</h2>
            @for (use of v.uses; track use.ref.id) {
              <div class="row"><dl-ref [ref]="use.ref" /><span class="sub">{{ use.evidence }}×</span></div>
            } @empty { <p class="sub">–</p> }
            <h2 class="h3 gap">{{ i18n.t('usedByParts') }}</h2>
            @for (use of v.usedBy; track use.ref.id) {
              <div class="row"><dl-ref [ref]="use.ref" /><span class="sub">{{ use.evidence }}×</span></div>
            } @empty { <p class="sub">–</p> }
          </section>
        </div>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .gap { margin-top: 14px; }`,
})
export class PartView {
  readonly app = input.required<string>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ app: this.app(), id: this.id() }), ({ app, id }) => this.api.part(app, id));
  private readonly label = computed(() => this.view.value()?.ref.label ?? this.id());

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.label(), link: ['/app', this.app(), 'part', this.id()] }], 'helpPart', this.view.value()?.files ?? []));
  }
}
