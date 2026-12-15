import { Component, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { CallTable } from '../ui/call-table';
import { RefLink } from '../ui/ref-link';
import { ReachedFromOutside } from './reachability';

/** An operation of a description of interfaces with its endpoint and the calls and routes of the frontends using it. */
@Component({
  selector: 'dl-operation',
  imports: [RouterLink, RefLink, ProblemNote, CallTable, ReachedFromOutside],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ i18n.t('operations') }}</span></h1>
          <p class="mono">{{ v.row.method }} {{ v.row.path }} · <a [routerLink]="['/specification', v.specification]">{{ v.specification }}</a></p>
          @if (v.row.application) { <p><dl-ref [ref]="v.row.application" /></p> }
          <p>{{ i18n.t('endpoint') }}: @if (v.row.endpoint) { <dl-ref [ref]="v.row.endpoint" />@if (v.row.handler) {.{{ v.row.handler }}} } @else { – }</p>
          <p>{{ i18n.t('startsUseCase') }}: @if (v.row.useCase) { <dl-ref [ref]="v.row.useCase" /> } @else { – }</p>
          @if (v.routes.length > 0) {
            <p>{{ i18n.t('routes') }}: @for (route of v.routes; track route.id; let last = $last) { <dl-ref [ref]="route" />@if (!last) {, } }</p>
          }
        </section>
        @if (v.frontend; as frontend) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('calls') }}</h2>
            <dl-call-table [frontend]="frontend.id" [calls]="v.calls" />
          </section>
        }
        @if (v.row.application; as application) {
          <dl-reached-from-outside [app]="application.id" [operations]="[v.row.method + ' ' + v.row.path]" />
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }`,
})
export class OperationPage {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.id(), (id) => this.api.operation(id));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/operation', this.id()] }],
      'helpOperation', []));
  }
}
