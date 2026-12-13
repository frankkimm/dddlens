import { Component, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { CallTable } from '../ui/call-table';
import { Graph } from '../ui/graph';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { SourceCode } from '../ui/source-code';

/** A component or service of a frontend: its code, the routes it appears on, what it uses and what uses it, its calls. */
@Component({
  selector: 'dl-frontend-element',
  imports: [RefLink, ProblemNote, Graph, SourceCode, CallTable],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }}
            <span class="chip">{{ v.kind === 'COMPONENT' ? i18n.t('component') : i18n.t('service') }}</span></h1>
          <p><dl-ref [ref]="v.frontend" />@if (v.selector) { · {{ i18n.t('selector') }}: <code>{{ v.selector }}</code> }</p>
          @if (v.location) { <p class="sub mono">{{ v.location }}</p> }
        </section>
        @if (v.nodes.length > 1) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('drawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="v.ref.label" direction="DOWN" />
          </section>
        }
        <div class="grid3">
          <section class="card">
            <h2 class="h3">{{ i18n.t('routes') }}</h2>
            <ul class="refs">
              @for (route of v.routes; track route.id) { <li><dl-ref [ref]="route" /></li> } @empty { <li>–</li> }
            </ul>
          </section>
          <section class="card">
            <h2 class="h3">{{ i18n.t('uses') }}</h2>
            <ul class="refs">
              @for (used of v.uses; track used.id) { <li><dl-ref [ref]="used" /></li> } @empty { <li>–</li> }
            </ul>
          </section>
          <section class="card">
            <h2 class="h3">{{ i18n.t('usedBy') }}</h2>
            <ul class="refs">
              @for (user of v.usedBy; track user.id) { <li><dl-ref [ref]="user" /></li> } @empty { <li>–</li> }
            </ul>
          </section>
        </div>
        @if (v.calls.length > 0) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('calls') }}</h2>
            <dl-call-table [frontend]="frontend()" [calls]="v.calls" />
          </section>
        }
        <section class="card">
          <dl-source-code [app]="frontend()" [id]="id()" [auto]="true" />
        </section>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }
    .grid3 { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); }
    .refs { list-style: none; margin: 0; padding: 0; display: grid; gap: 4px; }`,
})
export class FrontendElementPage {
  readonly frontend = input.required<string>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ frontend: this.frontend(), id: this.id() }),
    ({ frontend, id }) => this.api.frontendElement(frontend, id));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.frontend(), link: ['/frontend', this.frontend()] },
      { label: this.id(), link: ['/frontend', this.frontend(), 'element', this.id()] }], 'helpFrontendElement', []));
  }
}
