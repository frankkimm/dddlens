import { Component, effect, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/**
 * A description of interfaces: the backend offering it, its operations with endpoint and use case, the frontends and
 * routes using it, the calls to the backend no operation fits and what does not fit.
 */
@Component({
  selector: 'dl-specification',
  imports: [RefLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ i18n.t('specification') }}</span></h1>
          <p>{{ i18n.t('source') }}:
            @if (v.file) { <a [href]="url(v.file)" class="mono">{{ v.source }}</a> }
            @else { <span class="mono">{{ v.source }}</span> }</p>
          <p>{{ i18n.t('provider') }}: @if (v.provider) { <dl-ref [ref]="v.provider" /> } @else { {{ i18n.t('noProvider') }} }</p>
          <p>{{ i18n.t('consumers') }}: @for (consumer of v.consumers; track consumer.id; let last = $last) { <dl-ref [ref]="consumer" />@if (!last) {, } }</p>
          @if (v.routes.length > 0) {
            <p>{{ i18n.t('routes') }}: @for (route of v.routes; track route.application + route.id; let last = $last) { <dl-ref [ref]="route" />@if (!last) {, } }</p>
          }
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('operations') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('operations') }}</th><th scope="col">{{ i18n.t('path') }}</th>
              <th scope="col">{{ i18n.t('endpoint') }}</th><th scope="col">{{ i18n.t('startsUseCase') }}</th>
              <th scope="col">{{ i18n.t('calls') }}</th></tr></thead>
            <tbody>
              @for (operation of v.operations; track operation.ref.id) {
                <tr>
                  <td><dl-ref [ref]="operation.ref" /></td>
                  <td class="mono">{{ operation.method }} {{ operation.path }}</td>
                  <td>@if (operation.endpoint) { <dl-ref [ref]="operation.endpoint" />@if (operation.handler) {.{{ operation.handler }}} } @else { – }</td>
                  <td>@if (operation.useCase) { <dl-ref [ref]="operation.useCase" /> } @else { – }</td>
                  <td>{{ operation.callers }}</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
        @if (v.unmatched.length > 0) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('unmatched') }}</h2>
            <table class="t">
              <tbody>
                @for (call of v.unmatched; track $index) {
                  <tr><td>{{ call.owner }}.{{ call.member }}</td><td class="mono">{{ call.method }} {{ call.path ?? '' }}</td>
                    <td class="mono">{{ call.location }}</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
        @if (v.findings.length > 0) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('findings') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('findings') }}</th><th scope="col">{{ i18n.t('element') }}</th>
                <th scope="col">{{ i18n.t('reason') }}</th></tr></thead>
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
export class SpecificationPage {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.id(), (id) => this.api.specification(id));

  protected url(file: string): string {
    return this.api.fileUrl(file);
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/specification', this.id()] }],
      'helpSpecification', []));
  }
}
