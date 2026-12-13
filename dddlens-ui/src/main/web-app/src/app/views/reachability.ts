import { Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { AccessRow, ElementRef } from '../core/api/types';
import { routeOf } from '../core/routes';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { ProblemNote } from '../ui/problem-note';

/**
 * The tab „Reachability“ of the operations of an application: per environment the accesses from outside with
 * hosts and path, the operations each reaches and whether it opens management endpoints such as health or metrics.
 * The chosen environment comes first and is marked.
 */
@Component({
  selector: 'dl-reachability',
  imports: [RouterLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <section class="card">
        <h2 class="h3">{{ i18n.t('ops.reachability') }}</h2>
        <p class="sub">{{ i18n.t('ops.helpReachability') }}</p>
        @if (rows().length === 0) {
          <p>{{ i18n.t('ops.noReachability') }}</p>
        } @else {
          <div class="scroll" tabindex="0" role="region" [attr.aria-label]="i18n.t('ops.reachability')">
            <table class="table">
              <thead><tr>
                <th scope="col">{{ i18n.t('ops.environment') }}</th>
                <th scope="col">{{ i18n.t('ops.access') }}</th>
                <th scope="col">{{ i18n.t('ops.hosts') }}</th>
                <th scope="col">{{ i18n.t('ops.path') }}</th>
                <th scope="col">{{ i18n.t('ops.operations') }}</th>
              </tr></thead>
              <tbody>
                @for (row of rows(); track $index) {
                  <tr [class.here]="row.environment === environment()" [class.management]="row.management">
                    <td>{{ row.environment }}</td>
                    <td class="mono">{{ row.access }}</td>
                    <td class="mono hosts">{{ row.hosts.join(', ') }}</td>
                    <td class="mono">{{ row.path }}
                      @if (row.management) { <small class="pill warn">{{ i18n.t('ops.managementExposed') }}</small> }</td>
                    <td>
                      @for (operation of row.operations; track operation) {
                        @if (endpointOf(row, operation); as endpoint) {
                          <a class="mono op" [routerLink]="link(endpoint)">{{ operation }}</a>
                        } @else {
                          <a class="mono op" [routerLink]="['/search']" [queryParams]="{ q: pathOf(operation) }">{{ operation }}</a>
                        }
                      } @empty {
                        <span class="sub">{{ i18n.t('ops.noOperation') }}</span>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
        @if (v.findings.length > 0) {
          <ul class="found">@for (finding of v.findings; track $index) { <li><span class="mono">{{ finding.code }}</span> {{ finding.message }}</li> }</ul>
        }
      </section>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .scroll { overflow-x: auto; }
    .table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .table th, .table td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--line); vertical-align: top; }
    .table thead th { color: var(--muted); font-weight: 500; }
    .here { background: var(--hover); }
    .op { display: block; white-space: nowrap; }
    /* long host names break anywhere, so that the operations keep their width */
    .hosts { overflow-wrap: anywhere; min-width: 12em; }
    .pill.warn { color: var(--warn); border-color: var(--warn); margin-left: 6px; white-space: nowrap; }
    .found { color: var(--warn); }`,
})
export class Reachability {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  /** The application. */
  readonly app = input.required<string>();
  /** The environment chosen on the page. */
  readonly environment = input.required<string>();
  protected readonly view = load(() => this.app(), (app) => this.api.reachability(app));
  /** The rows, those of the chosen environment first. */
  protected readonly rows = computed<AccessRow[]>(() => {
    const rows = this.view.value()?.rows ?? [];
    const here = this.environment();
    return [...rows.filter((row) => row.environment === here), ...rows.filter((row) => row.environment !== here)];
  });

  /** The address of an endpoint: its interface with the operation marked. */
  protected readonly link = routeOf;

  /** The endpoint of an offered interface that an operation is; none when unknown, then the search helps. */
  protected endpointOf(row: AccessRow, operation: string): ElementRef | undefined {
    return (row.endpoints ?? []).find((endpoint) => endpoint.label === operation);
  }

  /** The path of an operation written as „METHOD /path“. */
  protected pathOf(operation: string): string {
    return operation.slice(operation.indexOf(' ') + 1);
  }
}

/**
 * The paths from outside to some operations, as a short list for the pages of an interface or an operation: per
 * environment the hosts and the path of the access.
 */
@Component({
  selector: 'dl-reached-from-outside',
  template: `
    @if (rows().length > 0) {
      <section class="card" [attr.aria-label]="i18n.t('ops.reachedFromOutside')">
        <h2 class="h3">{{ i18n.t('ops.reachedFromOutside') }}</h2>
        <ul class="reach">
          @for (row of rows(); track $index) {
            <li><span class="env">{{ row.environment }}</span>
              <span class="mono">{{ row.hosts.join(', ') || '–' }}{{ row.path }}</span>
              <small class="sub">{{ row.access }}</small>
              @if (row.management) { <small class="pill warn">{{ i18n.t('ops.managementExposed') }}</small> }</li>
          }
        </ul>
      </section>
    }`,
  styles: `
    .reach { list-style: none; padding: 0; margin: 0; display: grid; gap: 4px; }
    .env { font-weight: 600; margin-right: 6px; }
    .pill.warn { color: var(--warn); border-color: var(--warn); margin-left: 6px; }`,
})
export class ReachedFromOutside {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  /** The application. */
  readonly app = input.required<string>();
  /** The operations, as „METHOD /path“. */
  readonly operations = input.required<string[]>();
  private readonly view = load(() => this.app(), (app) => this.api.reachability(app));
  /** The accesses that reach at least one of the operations. */
  protected readonly rows = computed<AccessRow[]>(() => {
    const wanted = new Set(this.operations());
    return (this.view.value()?.rows ?? []).filter((row) => row.operations.some((operation) => wanted.has(operation)));
  });
}
