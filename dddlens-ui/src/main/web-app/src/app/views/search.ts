import { Component, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { routeOf } from '../core/routes';
import { groupName, hitNote } from '../core/search';
import { ProblemNote } from '../ui/problem-note';

/** All hits of a search, grouped by kind, each with the same note as in the list below the search field. */
@Component({
  selector: 'dl-search',
  imports: [RouterLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ i18n.t('searchHits').replace('{q}', q() ?? '') }}</h1>
          @if (v.groups.length === 0) { <p class="sub">{{ i18n.t('noHits') }}</p> }
        </section>
        @for (group of v.groups; track group.kind) {
          <section class="card" [attr.aria-labelledby]="'group-' + group.kind">
            <h2 class="h3" [id]="'group-' + group.kind">{{ name(group.kind) }} ({{ group.hits.length }})</h2>
            <ul class="hits">
              @for (hit of group.hits; track hit.ref.kind + hit.ref.application + hit.ref.id + hit.ref.label) {
                <li><a [routerLink]="link(hit.ref)">{{ hit.ref.label }}</a> <span class="sub">{{ note(hit) }}</span></li>
              }
            </ul>
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin: 0; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .hits { margin: 0; padding-left: 18px; display: flex; flex-direction: column; gap: 4px; }
    .hits li { overflow-wrap: anywhere; }`,
})
export class SearchPage {
  readonly q = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.q() ?? '', (q) => this.api.search(q, true));
  protected readonly link = routeOf;

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('search'), link: ['/search'] }], 'helpSearch'));
  }

  protected name(kind: string): string {
    return groupName(this.i18n, kind);
  }

  protected note(hit: Parameters<typeof hitNote>[1]): string {
    return hitNote(this.i18n, hit);
  }
}
