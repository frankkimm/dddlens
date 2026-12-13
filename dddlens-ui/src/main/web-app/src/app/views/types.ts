import { Component, computed, effect, inject, input } from '@angular/core';
import { Router } from '@angular/router';
import { ApiService, TypeFilter } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { NamePipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/** The types of an application, searchable and filtered; the filters are part of the address (FR-007, FR-076). */
@Component({
  selector: 'dl-types',
  imports: [RefLink, ProblemNote, NamePipe],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('types') }} · {{ app() }}</h1>
          @if (view.value(); as v) {
            <p class="sub" aria-live="polite">{{ v.rows.length }} {{ i18n.t('ofTypes') }} {{ v.total }}</p>
          }
        </section>
        <section class="card filters" [attr.aria-label]="i18n.t('types')">
          <label>{{ i18n.t('filterName') }}
            <input class="field" type="search" [value]="q() ?? ''" (input)="set({ q: $any($event.target).value })">
          </label>
          <label>{{ i18n.t('role') }}
            <select class="field" (change)="set({ role: $any($event.target).value })">
              <option value="">{{ i18n.t('filterAll') }}</option>
              @for (option of view.value()?.roles ?? []; track option) { <option [value]="option" [selected]="option === role()">{{ option }}</option> }
            </select>
          </label>
          <label>{{ i18n.t('source') }}
            <select class="field" (change)="set({ source: $any($event.target).value })">
              <option value="">{{ i18n.t('filterAll') }}</option>
              @for (option of view.value()?.sources ?? []; track option) { <option [value]="option" [selected]="option === source()">{{ option | name }}</option> }
            </select>
          </label>
          <label>{{ i18n.t('layer') }}
            <select class="field" (change)="set({ layer: $any($event.target).value })">
              <option value="">{{ i18n.t('filterAll') }}</option>
              @for (option of view.value()?.layers ?? []; track option) { <option [value]="option" [selected]="option === layer()">{{ option }}</option> }
            </select>
          </label>
          <label>{{ i18n.t('part') }}
            <select class="field" (change)="set({ part: $any($event.target).value })">
              <option value="">{{ i18n.t('filterAll') }}</option>
              @for (option of view.value()?.parts ?? []; track option) { <option [value]="option" [selected]="option === part()">{{ option }}</option> }
            </select>
          </label>
          <label class="check"><input type="checkbox" [checked]="noRole() === 'true'" (change)="set({ noRole: $any($event.target).checked })"> {{ i18n.t('onlyWithoutRole') }}</label>
        </section>
        <section class="card scroll-x">
          @if (view.value(); as v) {
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('types') }}</th><th scope="col">{{ i18n.t('roles') }}</th><th scope="col">{{ i18n.t('source') }}</th><th scope="col">{{ i18n.t('layer') }}</th><th scope="col">{{ i18n.t('part') }}</th></tr></thead>
              <tbody>
                @for (row of v.rows; track row.ref.id) {
                  <tr>
                    <td><dl-ref [ref]="row.ref" /></td>
                    <td>{{ row.roles.length ? row.roles.join(', ') : '– ' + i18n.t('withoutRole') + ' –' }}</td>
                    <td>{{ row.source | name }}</td>
                    <td>{{ row.layer }}@if (row.module) { <span class="sub"> · {{ row.module }}</span> }</td>
                    <td>{{ row.part }}</td>
                  </tr>
                }
              </tbody>
            </table>
            @if (v.rows.length === 0) {
              <p class="sub">{{ i18n.t('noTypeMatches') }} <button class="btn small" type="button" (click)="reset()">{{ i18n.t('resetFilters') }}</button></p>
            }
          } @else {
            <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
          }
        </section>
      </div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
    .filters label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--muted); }
    .filters .check { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); min-height: 36px; }`,
})
export class TypesView {
  readonly app = input.required<string>();
  readonly q = input<string>();
  readonly role = input<string>();
  readonly source = input<string>();
  readonly layer = input<string>();
  readonly part = input<string>();
  readonly noRole = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly filter = computed<TypeFilter>(() => ({
    q: this.q(), role: this.role(), source: this.source(), layer: this.layer(), part: this.part(),
    noRole: this.noRole() === 'true',
  }));
  protected readonly view = load(() => ({ app: this.app(), filter: this.filter() }),
    ({ app, filter }) => this.api.types(app, filter));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('types'), link: ['/app', this.app(), 'types'] }], 'helpTypes'));
  }

  protected set(change: Partial<Record<keyof TypeFilter, string | boolean>>): void {
    const params: Record<string, string | null> = {};
    for (const [key, value] of Object.entries(change)) {
      params[key] = value === '' || value === false ? null : String(value);
    }
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge', replaceUrl: 'q' in change });
  }

  protected reset(): void {
    void this.router.navigate([], { queryParams: {} });
  }
}
