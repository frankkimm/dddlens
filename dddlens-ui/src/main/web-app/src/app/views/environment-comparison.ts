import { Component, computed, inject, input } from '@angular/core';
import { Router } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { EnvironmentDifferenceRow } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { ProblemNote } from '../ui/problem-note';

/**
 * The tab „Compare“ of the operations of an application: what is delivered in the chosen environment against another
 * one – charts, images, values of the configuration (secrets only by their source) and resources. The other
 * environment is kept in the address ({@code ?with=}), so that a comparison can be passed on.
 */
@Component({
  selector: 'dl-environment-comparison',
  imports: [ProblemNote],
  template: `
    <section class="card">
      <h2 class="h3">{{ i18n.t('ops.compare') }}</h2>
      <p class="sub">{{ i18n.t('ops.helpCompare') }}</p>
      @if (others().length === 0) {
        <p>{{ i18n.t('ops.compareNone') }}</p>
      } @else {
        <label class="row pick">{{ i18n.t('ops.compareWith') }}
          <select (change)="choose($any($event.target).value)">
            @for (environment of others(); track environment) {
              <option [value]="environment" [selected]="environment === other()">{{ environment }}</option>
            }
          </select>
        </label>
        @if (view.problem(); as problem) {
          <dl-problem [problem]="problem" />
        } @else if (view.value(); as v) {
          @if (v.rows.length === 0) {
            <p>{{ i18n.t('ops.compareAlike') }}</p>
          } @else {
            <div class="scroll" tabindex="0" role="region" [attr.aria-label]="i18n.t('ops.compare')">
              <table class="table">
                <thead><tr>
                  <th scope="col">{{ i18n.t('ops.compareAspect') }}</th>
                  <th scope="col">{{ i18n.t('ops.compareSubject') }}</th>
                  <th scope="col">{{ v.from }}</th>
                  <th scope="col">{{ v.to }}</th>
                </tr></thead>
                <tbody>
                  @for (row of v.rows; track $index) {
                    <tr>
                      <td>{{ aspect(row) }}</td>
                      <td class="mono">{{ row.subject }}</td>
                      <td class="mono" [class.absent]="row.before === null">{{ shown(row, row.before) }}</td>
                      <td class="mono" [class.absent]="row.after === null">{{ shown(row, row.after) }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        } @else {
          <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
        }
      }
    </section>`,
  styles: `
    .pick { gap: 8px; align-items: center; margin-bottom: 8px; }
    .scroll { overflow-x: auto; }
    .table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .table th, .table td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--line); vertical-align: top; }
    .table thead th { color: var(--muted); font-weight: 500; }
    .absent { color: var(--muted); }`,
})
export class EnvironmentComparison {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  /** The application. */
  readonly app = input.required<string>();
  /** The environment chosen on the page. */
  readonly environment = input.required<string>();
  /** The environments the application is delivered to. */
  readonly environments = input.required<string[]>();
  /** The environment to compare with, from the address; without it the next other one. */
  readonly with = input<string>();
  protected readonly others = computed(() => this.environments().filter((name) => name !== this.environment()));
  protected readonly other = computed(() => {
    const wanted = this.with();
    return wanted && this.others().includes(wanted) ? wanted : this.others()[0];
  });
  protected readonly view = load(() => [this.app(), this.environment(), this.other()] as const,
    ([app, from, to]) => to === undefined ? new Promise<never>(() => undefined)
      : this.api.environmentComparison(app, from, to));

  protected choose(environment: string): void {
    void this.router.navigate([], { queryParams: { with: environment }, queryParamsHandling: 'merge' });
  }

  protected aspect(row: EnvironmentDifferenceRow): string {
    return this.i18n.t(('ops.aspect.' + row.aspect) as TextKey);
  }

  /** A value of one side as shown: a resource that exists is named in the language of the UI. */
  protected shown(row: EnvironmentDifferenceRow, value: string | null): string {
    if (value === null) {
      return '–';
    }
    return row.aspect === 'RESOURCE' && value === 'present' ? this.i18n.t('ops.present') : value;
  }
}
