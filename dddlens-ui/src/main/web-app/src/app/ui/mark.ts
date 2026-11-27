import { Component, computed, inject, input } from '@angular/core';
import type { ElementRef } from '../core/api/types';
import { Comparison } from '../core/comparison';
import { I18n } from '../core/i18n';

/** Tag beside an element during a comparison: new, removed or changed, as text, not by colour alone. */
@Component({
  selector: 'dl-mark',
  template: `@if (mark(); as m) { <span class="tag mark" [class]="'tag mark ' + m.toLowerCase()">{{ text() }}</span> }`,
})
export class MarkTag {
  readonly ref = input.required<ElementRef>();
  private readonly comparison = inject(Comparison);
  private readonly i18n = inject(I18n);

  protected readonly mark = computed(() => this.comparison.mark(this.ref()));
  protected readonly text = computed(() => {
    switch (this.mark()) {
      case 'ADDED':
        return this.i18n.t('markAdded');
      case 'REMOVED':
        return this.i18n.t('markRemoved');
      default:
        return this.i18n.t('markChanged');
    }
  });
}
