import { Component, inject, input } from '@angular/core';
import type { ExcerptLine } from '../core/api/types';
import { I18n } from '../core/i18n';

/** The change of a file as lines with numbers: added, removed and up to three unchanged lines around them. */
@Component({
  selector: 'dl-excerpt',
  template: `
    <pre class="diff" role="region" tabindex="0" [attr.aria-label]="i18n.t('fileChange')">@for (line of lines(); track $index) {<span [class]="'line ' + line.kind.toLowerCase()"><span class="no">{{ line.kind === 'GAP' ? '' : line.number }}</span>{{ mark(line.kind) }} {{ line.text }}</span>
}</pre>`,
  styles: `
    .diff { background: var(--code); border-radius: var(--radius-box); padding: 8px 0; overflow-x: auto;
      font-family: var(--mono); font-size: 12px; margin: 6px 0; }
    .line { display: block; padding: 0 10px; white-space: pre; }
    .line.added { background: var(--new-soft); color: var(--new); }
    .line.removed { background: var(--del-soft); color: var(--del); }
    .no { display: inline-block; min-width: 3ch; color: var(--muted); margin-right: 8px; text-align: right; }`,
})
export class Excerpt {
  readonly lines = input.required<ExcerptLine[]>();
  protected readonly i18n = inject(I18n);

  protected mark(kind: string): string {
    return kind === 'ADDED' ? '+' : kind === 'REMOVED' ? '−' : ' ';
  }
}
