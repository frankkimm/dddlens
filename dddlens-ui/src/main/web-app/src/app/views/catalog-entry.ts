import { Component, computed, inject, input } from '@angular/core';
import type { CatalogRow } from '../core/api/types';
import { I18n } from '../core/i18n';
import { RefLink } from '../ui/ref-link';

/**
 * The entry of the software catalogue for an application: title, owner, product system, lifecycle, the interfaces it
 * provides and consumes, its links and those of its product system and business area. Nothing is shown for an application the catalogue does not name.
 */
@Component({
  selector: 'dl-catalog-entry',
  imports: [RefLink],
  template: `
    @if (entry(); as e) {
      <section class="card" [attr.aria-label]="i18n.t('ops.catalog')">
        <h2 class="h3">{{ i18n.t('ops.catalog') }}</h2>
        <dl class="facts">
          <dt>{{ i18n.t('ops.component') }}</dt><dd>{{ e.title || e.name }} <span class="mono sub">{{ e.file }}</span></dd>
          @if (e.owner) { <dt>{{ i18n.t('ops.owner') }}</dt><dd>{{ e.owner }}</dd> }
          @if (e.system) { <dt>{{ i18n.t('ops.productSystem') }}</dt><dd>{{ e.system }}</dd> }
          @if (e.area) { <dt>{{ i18n.t('ops.businessArea') }}</dt><dd>{{ e.area }}</dd> }
          @if (e.lifecycle) { <dt>{{ i18n.t('ops.lifecycle') }}</dt><dd>{{ e.lifecycle }}</dd> }
          @if (e.provides.length > 0) { <dt>{{ i18n.t('ops.providesApis') }}</dt><dd class="mono">@for (api of e.provides; track api; let last = $last) { @if (spec(api); as ref) { <dl-ref [ref]="ref" /> } @else { {{ api }} }@if (!last) {, } }</dd> }
          @if (e.consumes.length > 0) { <dt>{{ i18n.t('ops.consumesApis') }}</dt><dd class="mono">@for (api of e.consumes; track api; let last = $last) { @if (spec(api); as ref) { <dl-ref [ref]="ref" /> } @else { {{ api }} }@if (!last) {, } }</dd> }
          @if (e.links.length > 0) {
            <dt>{{ i18n.t('ops.links') }}</dt>
            <dd>@for (link of e.links; track link.url; let last = $last) { <a [href]="link.url" target="_blank" rel="noopener">{{ link.title }}</a>@if (!last) {, } }</dd>
          }
          @if (e.systemLinks.length > 0) {
            <dt>{{ i18n.t('ops.productSystemLinks') }}</dt>
            <dd>@for (link of e.systemLinks; track link.url; let last = $last) { <a [href]="link.url" target="_blank" rel="noopener">{{ link.title }}</a>@if (!last) {, } }</dd>
          }
          @if (e.areaLinks.length > 0) {
            <dt>{{ i18n.t('ops.businessAreaLinks') }}</dt>
            <dd>@for (link of e.areaLinks; track link.url; let last = $last) { <a [href]="link.url" target="_blank" rel="noopener">{{ link.title }}</a>@if (!last) {, } }</dd>
          }
        </dl>
      </section>
    }`,
  styles: `
    .facts { display: grid; grid-template-columns: max-content 1fr; gap: 4px 12px; margin: 0; font-size: 13px; }
    .facts dt { color: var(--muted); }
    .facts dd { margin: 0; overflow-wrap: anywhere; }`,
})
export class CatalogEntry {
  protected readonly i18n = inject(I18n);
  /** The application. */
  readonly app = input.required<string>();
  /** The entries of the catalogue, as the environment matrix delivers them. */
  readonly entries = input.required<CatalogRow[]>();
  protected readonly entry = computed(() => this.entries().find((row) => row.kind === 'component'
    && row.application?.id === this.app()));

  /** The specification an interface of the catalogue was read into, by the name of its entry; a reference like api:name too. */
  protected spec(api: string) {
    const name = api.substring(api.indexOf(':') + 1).replace(/^.*\//, '');
    return this.entries().find((row) => row.kind === 'api' && row.name === name)?.specification ?? null;
  }
}
