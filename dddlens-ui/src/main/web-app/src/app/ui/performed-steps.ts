import { Component, computed, inject, input } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import type { ElementRef } from '../core/api/types';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { RefLink } from './ref-link';

/**
 * The steps of processes a class performs or a use case serves, as links to their step pages; nothing without such
 * steps.
 */
@Component({
  selector: 'dl-performed-steps',
  imports: [RefLink],
  template: `
    @if (steps().length > 0) {
      <p class="performs"><span class="sub">{{ i18n.t('processPerforms') }}:</span>
        @for (step of steps(); track step.id) { <dl-ref [ref]="step" />@if (!$last) { , } }</p>
    }`,
  styles: `.performs { margin: 8px 0 0; }`,
})
export class PerformedSteps {
  readonly app = input.required<string>();
  /** Qualified name of the performing class, or of the entry of the use case. */
  readonly id = input.required<string>();
  /** Whether {@link id} names a use case rather than a class. */
  readonly useCase = input(false);
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly performers = load(() => this.app(), (app) => this.api.performers(app));
  protected readonly steps = computed<ElementRef[]>(() => {
    const rows = this.performers.value()?.performers ?? [];
    const id = this.id();
    const matching = rows.filter((row) => this.useCase()
      ? row.useCases.some((useCase) => useCase.id === id) : row.type.id === id);
    const seen = new Set<string>();
    return matching.flatMap((row) => row.steps).filter((step) => !seen.has(step.id) && !!seen.add(step.id));
  });
}
