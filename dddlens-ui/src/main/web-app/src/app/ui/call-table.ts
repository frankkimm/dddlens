import { Component, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { CallRow } from '../core/api/types';
import { I18n } from '../core/i18n';
import { RefLink } from './ref-link';
import { SourceCode } from './source-code';

/**
 * Calls of interfaces made by a frontend: who calls, with which HTTP method and path, where, and the operation it
 * meets. The caller leads to its page; "Code" opens the lines around the call below the row.
 */
@Component({
  selector: 'dl-call-table',
  imports: [RouterLink, RefLink, SourceCode],
  template: `
    <table class="t">
      <thead><tr><th scope="col">{{ i18n.t('calls') }}</th><th scope="col">HTTP</th>
        <th scope="col">{{ i18n.t('element') }}</th><th scope="col"><span class="visually-hidden">{{ i18n.t('code') }}</span></th>
        <th scope="col">{{ i18n.t('operations') }}</th></tr></thead>
      <tbody>
        @for (call of calls(); track $index) {
          <tr>
            <td><a [routerLink]="['/frontend', frontend(), 'element', call.owner]">{{ call.owner }}</a>.{{ call.member }}</td>
            <td class="mono">{{ call.method }} {{ call.path ?? '?' }}</td>
            <td class="mono place">{{ call.location }}</td>
            <td><button class="btn small" type="button" [attr.aria-expanded]="open() === $index"
                (click)="toggle($index)">{{ i18n.t('code') }}</button></td>
            <td>@if (call.operation) { <dl-ref [ref]="call.operation" /> } @else { – }</td>
          </tr>
          @if (open() === $index) {
            <tr class="excerpt"><td colspan="5">
              <dl-source-code [app]="frontend()" [id]="call.owner" [line]="lineOf(call.location)" [auto]="true"
                [excerpt]="true" [heading]="false" />
            </td></tr>
          }
        }
      </tbody>
    </table>`,
  styles: `
    .place { white-space: nowrap; }
    .excerpt td { background: var(--bg); }`,
})
export class CallTable {
  /** The frontend that makes the calls. */
  readonly frontend = input.required<string>();
  readonly calls = input.required<CallRow[]>();
  protected readonly i18n = inject(I18n);
  /** The row whose code is open. */
  protected readonly open = signal<number | undefined>(undefined);

  protected toggle(index: number): void {
    this.open.set(this.open() === index ? undefined : index);
  }

  /** The line of a place such as {@code src/app/x.service.ts:25}. */
  protected lineOf(location: string): number | undefined {
    const line = Number(location.slice(location.lastIndexOf(':') + 1));
    return Number.isInteger(line) && line > 0 ? line : undefined;
  }
}
