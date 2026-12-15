import { RouterLink } from '@angular/router';
import { Component, ElementRef, Injector, afterNextRender, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { ReachedFromOutside } from './reachability';
import type { InterfaceView as InterfaceData } from '../core/api/types';

/** An offered or used interface with its operations and the other side. */
@Component({
  selector: 'dl-interface',
  imports: [RouterLink, RefLink, ProblemNote, ReachedFromOutside],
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
          @if (v.specifications.length > 0) {
            <p>{{ i18n.t('specificationLink') }}: @for (spec of v.specifications; track spec.id; let last = $last) { <dl-ref [ref]="spec" />@if (!last) {, } }</p>
          }
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('operations') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('operations') }}</th><th scope="col">HTTP</th><th scope="col">{{ i18n.t('startsUseCase') }}</th></tr></thead>
            <tbody>
              @for (operation of v.operations; track $index) {
                <tr [class.here]="isMarked(operation)" [attr.tabindex]="isMarked(operation) ? -1 : null"
                    [attr.aria-current]="isMarked(operation) ? 'true' : null" [attr.data-marked]="isMarked(operation) || null">
                  <td>{{ operation.name }}</td>
                  <td class="mono">{{ operation.method }} {{ operation.path }}</td>
                  <td>@if (operation.useCase) { <dl-ref [ref]="operation.useCase" [from]="app()" /> } @else { – }</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
        @if (v.offered) { <dl-reached-from-outside [app]="app()" [operations]="httpOperations(v.operations)" /> }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    tr.here { background: var(--hover); outline: 2px solid var(--accent); outline-offset: -2px; }
    tr.here:focus-visible { outline-width: 3px; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }`,
})
export class InterfaceView {
  readonly app = input.required<string>();
  readonly id = input.required<string>();
  /** The operation to mark, as „METHOD /path“, e.g. reached from outside or found by the search. */
  readonly op = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ app: this.app(), id: this.id() }), ({ app, id }) => this.api.anInterface(app, id));

  /** The HTTP operations of the interface, as „METHOD /path“, to find the paths from outside to them. */
  protected httpOperations(operations: InterfaceData['operations']): string[] {
    return operations.filter((operation) => operation.method && operation.path)
      .map((operation) => `${operation.method} ${operation.path}`);
  }

  /** Whether an operation is the one to mark. */
  protected isMarked(operation: InterfaceData['operations'][number]): boolean {
    return !!this.op() && `${operation.method} ${operation.path}` === this.op();
  }

  constructor() {
    const host = inject(ElementRef<HTMLElement>);
    const injector = inject(Injector);
    // the marked operation gets the focus, so that the keyboard continues from there
    effect(() => {
      if (this.view.value() && this.op()) {
        afterNextRender(() => {
          const row = (host.nativeElement as HTMLElement).querySelector<HTMLElement>('tr[data-marked]');
          row?.scrollIntoView({ block: 'center' });
          row?.focus({ preventScroll: true });
        }, { injector });
      }
    });
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/app', this.app(), 'interface', this.id()] }],
      'helpInterface', this.view.value()?.files ?? []));
  }
}
