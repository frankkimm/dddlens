import { Component, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { Diagrams } from '../ui/diagrams';
import { Graph } from '../ui/graph';
import { CallTable } from '../ui/call-table';
import { RefLink } from '../ui/ref-link';

/** A route of a frontend: its components and services, the calls it reaches with their operations, endpoints and use cases. */
@Component({
  selector: 'dl-route',
  imports: [RouterLink, RefLink, ProblemNote, Diagrams, Graph, CallTable],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ i18n.t('routes') }}</span></h1>
          <p><dl-ref [ref]="v.frontend" /> · {{ i18n.t('component') }}:
            @if (v.component) { <a [routerLink]="['/frontend', frontend(), 'element', v.component]">{{ v.component }}</a> } @else { – }</p>
          <p>{{ i18n.t('components') }}:
            @for (name of v.components; track name; let last = $last) {
              @if (name.endsWith(' (external)')) { {{ name }} } @else { <a [routerLink]="['/frontend', frontend(), 'element', name]">{{ name }}</a> }@if (!last) {, }
            }</p>
          <p>{{ i18n.t('services') }}:
            @for (name of v.services; track name; let last = $last) {
              <a [routerLink]="['/frontend', frontend(), 'element', name]">{{ name }}</a>@if (!last) {, }
            } @empty { – }</p>
        </section>
        @if (v.nodes.length > 1) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('drawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="v.ref.label" direction="DOWN" />
          </section>
        }
        <dl-diagrams [files]="v.files" />
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('operations') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('operations') }}</th><th scope="col">HTTP</th>
              <th scope="col">{{ i18n.t('endpoint') }}</th><th scope="col">{{ i18n.t('startsUseCase') }}</th></tr></thead>
            <tbody>
              @for (operation of v.operations; track operation.ref.id) {
                <tr>
                  <td><dl-ref [ref]="operation.ref" /></td>
                  <td class="mono">{{ operation.method }} {{ operation.path }}</td>
                  <td>@if (operation.endpoint) { <dl-ref [ref]="operation.endpoint" />@if (operation.handler) {.{{ operation.handler }}} } @else { – }</td>
                  <td>@if (operation.useCase) { <dl-ref [ref]="operation.useCase" /> } @else { – }</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('calls') }}</h2>
          <dl-call-table [frontend]="frontend()" [calls]="v.calls" />
        </section>
        @if (v.findings.length > 0) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('findings') }}</h2>
            <table class="t">
              <tbody>
                @for (finding of v.findings; track $index) {
                  <tr><td>{{ finding.kind }}</td><td class="mono">{{ finding.element }}</td><td>{{ finding.reason }}</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }`,
})
export class RoutePage {
  readonly frontend = input.required<string>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ frontend: this.frontend(), id: this.id() }),
    ({ frontend, id }) => this.api.route(frontend, id));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.frontend(), link: ['/frontend', this.frontend()] },
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/frontend', this.frontend(), 'route', this.id()] }],
      'helpRoute', this.view.value()?.files ?? []));
  }
}
