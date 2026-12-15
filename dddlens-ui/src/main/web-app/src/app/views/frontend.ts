import { RouterLink } from '@angular/router';
import { Component, effect, inject, input, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { routeOf } from '../core/routes';
import { ProblemNote } from '../ui/problem-note';
import { Diagrams } from '../ui/diagrams';
import { Graph } from '../ui/graph';
import { RefLink } from '../ui/ref-link';

/** A frontend read from its sources: its routes as a tree, the operations it uses and the findings of the match. */
@Component({
  selector: 'dl-frontend',
  imports: [RouterLink, RefLink, ProblemNote, Diagrams, Graph],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ i18n.t('frontend') }}</span>
            @if (v.framework) { <span class="chip">{{ v.framework }}</span> }</h1>
          @if (v.system; as system) {
            <p class="system-line">{{ i18n.t('systemOf') }}: <span class="system-swatch" [style.--system-color]="system.color" aria-hidden="true"></span>{{ system.title }}
              <span class="muted">({{ system.origin === 'catalog' ? i18n.t('systemFromCatalog') : i18n.t('systemFromWorkspace') }})</span></p>
          }
          @if (v.problems.length > 0) { <p>{{ i18n.t('notRead') }}: {{ v.problems.join('; ') }}</p> }
          @if (v.specifications.length > 0) {
            <p>{{ i18n.t('specifications') }}: @for (spec of v.specifications; track spec.id; let last = $last) {
              <dl-ref [ref]="spec" /> → {{ spec.application || '–' }}@if (!last) {, } }</p>
          }
          @if (v.missingPackages.length > 0) {
            <p>{{ i18n.t('missingPackages') }}: <span class="mono">{{ v.missingPackages.join(', ') }}</span></p>
          }
        </section>
        @if (v.nodes.length > 1) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('drawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="v.ref.label" direction="DOWN" />
          </section>
        }
        <dl-diagrams [files]="v.files" />
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('routes') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('routes') }}</th><th scope="col">{{ i18n.t('component') }}</th>
              <th scope="col">{{ i18n.t('calls') }}</th><th scope="col">{{ i18n.t('findings') }}</th></tr></thead>
            <tbody>
              @for (route of v.routes; track route.ref.id + $index) {
                <tr>
                  <td [style.padding-left.px]="8 + route.depth * 16">
                    @if (route.component) { <a [routerLink]="link(route.ref)">{{ route.ref.label }}</a> }
                    @else { <span class="mono">{{ route.ref.label }}</span> }
                    @if (route.lazy) { <span class="chip">{{ i18n.t('lazy') }}</span> }
                  </td>
                  <td>@if (route.redirect) { {{ i18n.t('redirect') }} /{{ route.redirect }} } @else { @if (route.component) { <a [routerLink]="['/frontend', v.ref.id, 'element', route.component]">{{ route.component }}</a> } @else { – } }</td>
                  <td>{{ route.calls }}</td>
                  <td>{{ route.findings || '' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
        <section class="card scroll-x">
          <h2 class="h3">{{ i18n.t('operations') }}</h2>
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('operations') }}</th><th scope="col">HTTP</th>
              <th scope="col">{{ i18n.t('endpoint') }}</th><th scope="col">{{ i18n.t('startsUseCase') }}</th>
              <th scope="col">{{ i18n.t('callers') }}</th></tr></thead>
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
        <section class="card">
          <h2 class="h3">{{ i18n.t('prefixes') }} · {{ i18n.t('fix') }}</h2>
          <p class="sub">{{ i18n.t('prefixHelp') }}</p>
          <table class="t">
            <tbody>
              @for (p of v.prefixes; track p.prefix) {
                <tr><td class="mono">{{ p.prefix }}</td><td>→ {{ p.application }}</td>
                  <td>@if (p.rewrite !== null) { {{ i18n.t('rewrite') }} <span class="mono">'{{ p.rewrite }}'</span> }</td></tr>
              }
            </tbody>
          </table>
          <div class="actions">
            <label class="visually-hidden" for="prefix">{{ i18n.t('prefixes') }}</label>
            <input id="prefix" class="field mono" placeholder="/api/…" [value]="prefix()" (input)="prefix.set($any($event.target).value)">
            <label class="visually-hidden" for="prefix-application">{{ i18n.t('application') }}</label>
            <select id="prefix-application" class="field" [value]="application()" (change)="application.set($any($event.target).value)">
              <option value="">–</option>
              @for (a of v.applications; track a) { <option [value]="a">{{ a }}</option> }
            </select>
            <label class="visually-hidden" for="prefix-rewrite">{{ i18n.t('rewrite') }}</label>
            <input id="prefix-rewrite" class="field mono" [placeholder]="i18n.t('rewrite')" [value]="rewrite()" (input)="rewrite.set($any($event.target).value)">
            <button class="btn small" type="button" [disabled]="!prefix().trim()" (click)="setPrefix()">{{ i18n.t('setPrefix') }}</button>
          </div>
          @if (failure(); as f) { <p class="note error" role="alert">{{ f }}</p> }
        </section>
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
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }
    .system-line { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
    .system-swatch { display: inline-block; width: 18px; height: 12px; border: 3px solid var(--system-color); border-radius: 3px; background: var(--surface); }
    :host-context([data-theme='dark']) .system-swatch { border-color: color-mix(in srgb, var(--system-color) 55%, white); }
    @media (prefers-color-scheme: dark) { :host-context(html:not([data-theme='light'])) .system-swatch { border-color: color-mix(in srgb, var(--system-color) 55%, white); } }`,
})
export class FrontendPage {
  readonly frontend = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.frontend(), (name) => this.api.frontend(name));
  protected readonly link = routeOf;
  protected readonly prefix = signal('');
  protected readonly application = signal('');
  protected readonly rewrite = signal('');
  protected readonly failure = signal<string | undefined>(undefined);

  /** Writes the prefix into the workspace file and shows the prefixes now. */
  protected setPrefix(): void {
    this.failure.set(undefined);
    this.api.setPrefix(this.frontend(), this.prefix().trim(), this.application() || null,
      this.rewrite() === '' ? null : this.rewrite()).then(() => {
      this.prefix.set('');
      this.view.reload();
    }, (error: unknown) => this.failure.set(problemOf(error).detail));
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.frontend(), link: ['/frontend', this.frontend()] }],
      'helpFrontend', this.view.value()?.files ?? []));
  }
}
