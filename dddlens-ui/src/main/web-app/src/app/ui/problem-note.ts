import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { Problem } from '../core/api/types';
import { I18n } from '../core/i18n';

/** A problem of the server in words, with the next step (FR-079). */
@Component({
  selector: 'dl-problem',
  imports: [RouterLink],
  template: `
    <section class="card" role="alert">
      <h2>{{ problem().status === 404 ? i18n.t('notFound') : problem().code }}</h2>
      <p class="sub">{{ problem().detail }}</p>
      @if (problem().code === 'DDDLENS-004') {
        <a class="btn small" routerLink="/">{{ i18n.t('toStart') }}</a>
      } @else {
        <a class="btn small" routerLink="/system">{{ i18n.t('toSystem') }}</a>
      }
    </section>`,
})
export class ProblemNote {
  readonly problem = input.required<Problem>();
  protected readonly i18n = inject(I18n);
}
