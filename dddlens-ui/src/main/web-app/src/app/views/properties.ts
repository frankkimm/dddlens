import { Component, effect, inject, input, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { PropertyCell, PropertyRow } from '../core/api/types';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { SourceCode } from '../ui/source-code';

/**
 * The tab „Properties per environment“ of the operations of an application: one row per property the application
 * reads, one column per environment it is delivered to, the chosen environment marked. A row unfolds the way of the
 * value in the chosen environment: the line of the files of values that wins, the variable of the workload with the
 * configuration or secret it reads, the property with the profile, and the channels it names. Values of secrets are
 * never shown.
 */
@Component({
  selector: 'dl-properties',
  imports: [NgTemplateOutlet, RouterLink, ProblemNote, RefLink, SourceCode],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <section class="card">
        <h2 class="h3">{{ i18n.t('ops.properties') }}</h2>
        <p class="sub">{{ i18n.t('ops.helpProperties') }}</p>
        @if (v.rows.length === 0) {
          <p>{{ i18n.t('ops.noProperties') }}</p>
        } @else {
          <div class="scroll" tabindex="0" role="region" [attr.aria-label]="i18n.t('ops.properties')">
            <table class="table">
              <thead><tr>
                <th scope="col">{{ i18n.t('ops.property') }}</th>
                @for (column of v.environments; track column) {
                  <th scope="col" [class.here]="column === environment()">{{ column }}</th>
                }
                <th scope="col">{{ i18n.t('ops.readBy') }}</th>
              </tr></thead>
              <tbody>
                @for (row of v.rows; track row.key) {
                  <tr [class.open]="opened() === row.key">
                    <th scope="row">
                      <button type="button" class="link mono" [attr.aria-expanded]="opened() === row.key"
                        (click)="toggle(row.key)">{{ row.key }}</button>
                    </th>
                    @for (cell of row.values; track cell.environment) {
                      <td [class.here]="cell.environment === environment()" [class.none]="cell.source === 'NONE'">
                        <span class="mono">{{ shown(cell) }}</span>
                        <small class="sub via">{{ via(cell) }}</small>
                      </td>
                    }
                    <td>
                      <span class="readers">
                        @for (channel of row.channels; track channel) {
                          <a class="mono" [routerLink]="['/app', app(), 'channels']" [fragment]="channel"
                            [attr.aria-label]="i18n.t('ops.channel') + ' ' + channel">{{ channel }}</a>
                        }
                        @for (reader of row.readers ?? []; track reader.label; let i = $index) {
                          <span>
                            <!-- a class outside the model has no view: its name as text -->
                            @if (row.readersInModel?.[i] === false) {
                              <span class="mono">{{ reader.label }}</span>
                            } @else { <dl-ref class="mono" [ref]="reader" [from]="app()" /> }
                            @if (row.readerSources?.[i]?.web; as web) {
                              <a class="src" [href]="web" target="_blank" rel="noopener"
                                [attr.aria-label]="i18n.t('ops.sourceOf') + ' ' + reader.label">↗</a>
                            }
                          </span>
                        }
                      </span>
                    </td>
                  </tr>
                  @if (opened() === row.key) {
                    <tr class="flow-row"><td [attr.colspan]="v.environments.length + 2">
                      @if (current(row); as cell) {
                        <ol class="flow" [attr.aria-label]="i18n.t('ops.flow')">
                          @for (origin of cell.origins; track $index; let last = $last) {
                            <li [class.wins]="last"><span class="step">{{ i18n.t('ops.valuesLine') }}</span>
                              <ng-container *ngTemplateOutlet="place; context: { $implicit: origin }" />
                              @if (last && cell.origins.length > 1) { <small class="pill">{{ i18n.t('ops.wins') }}</small> }</li>
                          }
                          @for (entry of cell.entries ?? []; track $index) {
                            <li><span class="step">{{ i18n.t('ops.templateEntry') }}</span>
                              <ng-container *ngTemplateOutlet="place; context: { $implicit: entry }" /></li>
                          }
                          @if (cell.holder) {
                            <li><span class="step">{{ cell.source === 'SECRET' ? 'Secret' : 'ConfigMap' }}</span>
                              <span class="mono">{{ cell.holder }}</span></li>
                          }
                          @if (cell.variable) {
                            <li><span class="step">{{ i18n.t('ops.variable') }}</span> <span class="mono">{{ cell.variable }}</span></li>
                          }
                          <li><span class="step">{{ i18n.t('ops.property') }}</span> <span class="mono">{{ row.key }}</span>
                            <small class="sub">{{ i18n.t('ops.profile') }} {{ cell.profile }}</small>
                            @if (cell.place) {
                              @if (cell.configuration?.web; as web) {
                                <a class="mono small" [href]="web" target="_blank" rel="noopener">{{ cell.place }}</a>
                              } @else { <small class="mono sub">{{ cell.place }}</small> }
                            }</li>
                          <li><span class="step">{{ i18n.t('ops.value') }}</span> <span class="mono">{{ shown(cell) }}</span></li>
                          @for (channel of row.channels; track channel) {
                            <li><span class="step">{{ i18n.t('ops.channel') }}</span> <span class="mono">{{ channel }}</span></li>
                          }
                          @for (reader of row.readers ?? []; track reader.label; let i = $index) {
                            <li><span class="step">{{ i18n.t('ops.readInCode') }}</span>
                              @if (row.readerSources?.[i]?.web; as web) {
                                <a class="mono" [href]="web" target="_blank" rel="noopener">{{ reader.label }}</a>
                              } @else { <span class="mono">{{ reader.label }}</span> }</li>
                          }
                        </ol>
                        <ng-template #place let-at>
                          @if (at.web) {
                            <a class="mono" [href]="at.web" target="_blank" rel="noopener">{{ at.path }}:{{ at.line }}</a>
                          } @else { <span class="mono">{{ at.path }}:{{ at.line }}</span> }
                        </ng-template>
                        @if (cell.origins.length > 0) {
                          <dl-source-code [file]="cell.origins[cell.origins.length - 1]" [excerpt]="true" />
                        }
                      }
                    </td></tr>
                  }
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
    .none .mono { color: var(--warn); }
    .via { display: block; }
    .readers { display: flex; flex-direction: column; gap: 2px; }
    .src { margin-left: 4px; text-decoration: none; }
    .small { font-size: 12px; }
    .link { background: none; border: 0; padding: 0; color: var(--accent); cursor: pointer; text-align: left; }
    .flow { list-style: none; display: flex; flex-wrap: wrap; gap: 6px 4px; padding: 0; margin: 4px 0 8px; align-items: center; }
    .flow li { display: inline-flex; gap: 6px; align-items: baseline; border: 1px solid var(--line); border-radius: 6px; padding: 4px 8px; }
    .flow li + li::before { content: '→'; color: var(--muted); margin-right: 6px; }
    .flow .wins { border-color: var(--accent); }
    .step { color: var(--muted); font-size: 12px; }
    .found { color: var(--warn); }`,
})
export class Properties {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  /** The application. */
  readonly app = input.required<string>();
  /** The environment chosen on the page. */
  readonly environment = input.required<string>();
  protected readonly view = load(() => this.app(), (app) => this.api.properties(app));
  protected readonly opened = signal<string | undefined>(undefined);

  protected toggle(key: string): void {
    this.opened.set(this.opened() === key ? undefined : key);
  }

  /** The value of the chosen environment of a row. */
  protected current(row: PropertyRow): PropertyCell | undefined {
    return row.values.find((cell) => cell.environment === this.environment());
  }

  /** The value as shown: never that of a secret. */
  protected shown(cell: PropertyCell): string {
    if (cell.source === 'SECRET') {
      return this.i18n.t('ops.secretValue');
    }
    return cell.source === 'NONE' ? this.i18n.t('ops.noValue') : cell.value ?? '';
  }

  /** How the value reaches the property. */
  protected via(cell: PropertyCell): string {
    if (cell.source === 'FILE') {
      // a value without a known place, e.g. the default of the code, names only its profile
      return (cell.place ? this.i18n.t('ops.viaFile').replace('{place}', cell.place) : this.i18n.t('ops.viaProfile'))
        .replace('{profile}', cell.profile);
    }
    if (cell.source === 'DEFAULT') {
      return this.i18n.t('ops.viaCodeDefault');
    }
    if (cell.source === 'NONE') {
      return '';
    }
    return (cell.variable + (cell.holder ? ' ← ' + cell.holder : '')).trim();
  }
}

/**
 * The former address of the properties of an application: leads to the tab of the operations in the first
 * environment the application is delivered to.
 */
@Component({
  selector: 'dl-properties-redirect',
  imports: [ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      @if (v.environments.length === 0) { <section class="card"><p>{{ i18n.t('ops.notDelivered') }}</p></section> }
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
})
export class PropertiesRedirect {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  /** The application. */
  readonly app = input.required<string>();
  protected readonly view = load(() => this.app(), (app) => this.api.properties(app));

  constructor() {
    effect(() => {
      const first = this.view.value()?.environments[0];
      if (first) {
        void this.router.navigate(['/deployment', first, this.app(), 'properties'], { replaceUrl: true });
      }
    });
  }
}
