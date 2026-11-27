import { Component, computed, inject, input } from '@angular/core';
import type { ApplicationCard } from '../core/api/types';
import { I18n } from '../core/i18n';

/** Label of the outcome of the last run of an application; nothing for a successful run. */
@Component({
  selector: 'dl-state-tag',
  template: `@if (text(); as label) { <span class="tag" [class.del]="failed()" [class.warn]="!failed()">{{ label }}</span> }`,
})
export class StateTag {
  readonly state = input.required<ApplicationCard['state']>();
  private readonly i18n = inject(I18n);

  protected readonly failed = computed(() => this.state() === 'RUN_FAILED');
  protected readonly text = computed(() => {
    switch (this.state()) {
      case 'RUN_FAILED':
        return this.i18n.t('stateRunFailed').toUpperCase();
      case 'NEVER_RUN':
        return this.i18n.t('stateNeverRun').toUpperCase();
      case 'EXPORT_MISSING':
        return this.i18n.t('stateExportMissing').toUpperCase();
      default:
        return '';
    }
  });
}
