import { RouterLink } from '@angular/router';
import { Component, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/** An offered or used interface with its operations and the other side. */
@Component({
  selector: 'dl-interface',
  imports: [RouterLink, RefLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ v.offered ? i18n.t('offered') : i18n.t('used') }}</span></h1>
          <p class="sub mono">{{ v.ref.id }}</p>
          <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'export', find: v.ref.id }">
            {{ i18n.t('showInExport') }}</a>
          @if (v.target) { <p>{{ i18n.t('target') }}: <dl-ref [ref]="v.target" [from]="app()" /></p> }
          @if (v.callers.length > 0) {
            <p>{{ i18n.t('callers') }}: @for (caller of v.callers; track caller.id; let last = $last) { <dl-ref [ref]="caller" />@if (!last) {, } }</p>
          }
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('operations') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('operations') }}</th><th scope="col">HTTP</th><th scope="col">{{ i18n.t('startsUseCase') }}</th></tr></thead>
            <tbody>
              @for (operation of v.operations; track $index) {
                <tr>
                  <td>{{ operation.name }}</td>
                  <td class="mono">{{ operation.method }} {{ operation.path }}</td>
                  <td>@if (operation.useCase) { <dl-ref [ref]="operation.useCase" [from]="app()" /> } @else { – }</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
      </div>
    } @else {
      <div class="skeleton" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }`,
})
export class InterfaceView {
  readonly app = input.required<string>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ app: this.app(), id: this.id() }), ({ app, id }) => this.api.anInterface(app, id));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/app', this.app(), 'interface', this.id()] }],
      'helpInterface', this.view.value()?.files ?? []));
  }
}
