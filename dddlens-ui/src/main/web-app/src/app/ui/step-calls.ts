import { Component, inject, input } from '@angular/core';
import type { ProcessCallRow } from '../core/api/types';
import { I18n } from '../core/i18n';
import { RefLink } from './ref-link';

/**
 * The other systems a step of a process calls: each system with the interface it offers or the channel, and the
 * client the code calls it with; every part leads to its page.
 */
@Component({
  selector: 'dl-step-calls',
  imports: [RefLink],
  template: `
    @if (calls().length > 0) {
      <p class="calls">{{ i18n.t('processStepCalls') }}:
        @for (call of calls(); track call.label) {
          <span class="call">@if (call.target; as target) {
              <dl-ref [ref]="call.participant" /> (<dl-ref [ref]="target" />)
            } @else {
              <dl-ref [ref]="call.participant" [label]="call.label" />
            }@if (call.client; as client) {
              <span class="sub"> {{ i18n.t('processStepCallsVia') }} <dl-ref [ref]="client" /></span>
            }</span>@if (!$last) {, }
        }
      </p>
    }`,
  styles: `.calls { margin: 4px 0; }`,
})
export class StepCalls {
  /** The calls of the step. */
  readonly calls = input.required<ProcessCallRow[]>();
  protected readonly i18n = inject(I18n);
}
