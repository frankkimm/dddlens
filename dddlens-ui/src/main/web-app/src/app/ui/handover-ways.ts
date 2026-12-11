import { Component, inject, input } from '@angular/core';
import type { HandoverWay } from '../core/api/types';
import { I18n } from '../core/i18n';
import { RefLink } from './ref-link';

/**
 * Paths of handovers over tables up to a channel: the use cases that start a path, each table with the use case that
 * adds the entries and the one that reads them and writes on, and the channel at the end. Every use case is a link.
 */
@Component({
  selector: 'dl-handover-ways',
  imports: [RefLink],
  template: `
    @if (ways().length > 0) {
      <section class="card scroll-x">
        <h2 class="h3">{{ i18n.t('handoverWays') }}</h2>
        <p class="sub">{{ i18n.t('handoverWaysIntro') }}</p>
        @for (way of ways(); track $index) {
          <ol class="way" [attr.aria-label]="way.channel.label">
            <li>
              <span class="sub">{{ i18n.t('handoverTriggers') }}:</span>
              @if (way.triggers.length === 0) { <span class="sub">{{ i18n.t('handoverWithoutTrigger') }}</span> }
              @for (trigger of way.triggers; track trigger.id; let last = $last) {
                <dl-ref [ref]="trigger" />@if (!last) {, }
              }
            </li>
            @for (step of way.handovers; track $index) {
              <li><dl-ref [ref]="step.writer" /> → <span class="mono table"><dl-ref [ref]="step.table" /></span> →
                <dl-ref [ref]="step.reader" /></li>
            }
            <li><dl-ref [ref]="way.sender" /> → <span class="mono"><dl-ref [ref]="way.channel" /></span>
              @if (way.messageTypes.length > 0) {
                <span class="sub">({{ i18n.t('handoverSerialized') }}:
                  @for (type of way.messageTypes; track type.id; let last = $last) {
                    <dl-ref [ref]="type" />@if (!last) {, }
                  })</span>
              }
            </li>
          </ol>
        }
      </section>
    }`,
  styles: `
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }
    .way { margin: 8px 0 12px; padding-left: 20px; display: grid; gap: 4px; }
    .table { padding: 0 4px; border: 1px solid var(--line, #ccc); border-radius: 4px; }`,
})
export class HandoverWays {
  /** The paths to show; nothing is shown without any. */
  readonly ways = input.required<HandoverWay[]>();
  protected readonly i18n = inject(I18n);
}
