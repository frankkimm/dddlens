import { Component, computed, inject, input } from '@angular/core';
import type { CatalogRow } from '../core/api/types';
import { I18n } from '../core/i18n';

/**
 * The entry of the software catalogue for an application: title, owner, product system, lifecycle, the interfaces it
 * provides and consumes and its links. Nothing is shown for an application the catalogue does not name.
 */
@Component({
  selector: 'dl-catalog-entry',
  template: `
    @if (entry(); as e) {
      <section class="card" [attr.aria-label]="i18n.t('ops.catalog')">
        <h2 class="h3">{{ i18n.t('ops.catalog') }}</h2>
        <dl class="facts">
          <dt>{{ i18n.t('ops.component') }}</dt><dd>{{ e.title || e.name }} <span class="mono sub">{{ e.file }}</span></dd>
          @if (e.owner) { <dt>{{ i18n.t('ops.owner') }}</dt><dd>{{ e.owner }}</dd> }
          @if (e.system) { <dt>{{ i18n.t('ops.productSystem') }}</dt><dd>{{ e.system }}</dd> }
          @if (e.lifecycle) { <dt>{{ i18n.t('ops.lifecycle') }}</dt><dd>{{ e.lifecycle }}</dd> }
          @if (e.provides.length > 0) { <dt>{{ i18n.t('ops.providesApis') }}</dt><dd class="mono">{{ e.provides.join(', ') }}</dd> }
          @if (e.consumes.length > 0) { <dt>{{ i18n.t('ops.consumesApis') }}</dt><dd class="mono">{{ e.consumes.join(', ') }}</dd> }
          @if (e.links.length > 0) {
            <dt>{{ i18n.t('ops.links') }}</dt>
            <dd>@for (link of e.links; track link.url; let last = $last) { <a [href]="link.url" target="_blank" rel="noopener">{{ link.title }}</a>@if (!last) {, } }</dd>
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
}
