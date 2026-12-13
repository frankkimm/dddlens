import { Component, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { NamePipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/** Everything that reaches a table, an external system or a channel, across all applications. */
@Component({
  selector: 'dl-reach',
  imports: [RefLink, ProblemNote, NamePipe],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }}</h1>
          <p class="sub">{{ v.ref.kind | name }}</p>
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('whoReaches') }}</h2>
          @if (v.rows.length > 0) {
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('application') }}</th><th scope="col">{{ i18n.t('useCase') }}</th><th scope="col">{{ i18n.t('access') }}</th><th scope="col">{{ i18n.t('way') }}</th></tr></thead>
              <tbody>
                @for (row of v.rows; track $index) {
                  <tr>
                    <td><dl-ref [ref]="row.application" /></td>
                    <td><dl-ref [ref]="row.useCase" /></td>
                    <td [class.strong]="row.access === 'WRITE'">{{ row.access | name }}</td>
                    <td class="sub">@if (row.via) { {{ i18n.t('via') }} <dl-ref [ref]="row.via" /> ({{ row.via.application }}) } @else { {{ i18n.t('direct') }} }</td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <p class="sub">{{ i18n.t('nothingReaches') }}</p>
          }
        </section>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }
    .strong { font-weight: 600; }`,
})
export class ReachView {
  readonly kind = input.required<'table' | 'external' | 'channel'>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => ({ kind: this.kind(), id: this.id() }), ({ kind, id }) => this.api.reach(kind, id));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.id(), link: ['/reach', this.kind(), this.id()] }], 'helpReach'));
  }
}
