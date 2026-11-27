import { Component, computed, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { ElementRef } from '../core/api/types';
import { AccessFix } from '../core/access-fix';
import { Fix } from '../core/fix';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { routeOf } from '../core/routes';
import { NamePipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { MarkTag } from '../ui/mark';
import { RefLink } from '../ui/ref-link';

/** A use case as a path through the layers, from its callers to its targets. */
@Component({
  selector: 'dl-use-case',
  imports: [RouterLink, RefLink, ProblemNote, NamePipe, MarkTag],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="chip">{{ v.kind | name }}</span></h1>
          <p class="sub">{{ i18n.t('useCase') }} · {{ app() }}
            @if (v.part) { · {{ i18n.t('part') }} <dl-ref [ref]="v.part" /> }
            @if (v.input) { · {{ i18n.t('input') }} <dl-ref [ref]="v.input" /> }</p>
          <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'export', find: v.ref.id }">
            {{ i18n.t('showInExport') }}</a>
        </section>
        <section class="card scroll-x" [attr.aria-label]="i18n.t('useCase')">
          <div class="lanes">
            @for (column of v.columns; track column.key) {
              <div class="lane">
                <h2 class="lane-title">{{ column.key | name }}</h2>
                @for (box of column.boxes; track $index) {
                  @if (box.ref && column.key === 'TARGETS' && box.ref.kind === 'TABLE') {
                    <div class="table-box">
                      <a class="box ext" [routerLink]="link(box.ref)" [queryParams]="sideways(box.ref)">
                        <span>{{ box.label }} <dl-mark [ref]="box.ref" /></span>
                        @if (box.note) { <small>{{ box.note | name }}@if (box.configured) { · <span class="set">{{ i18n.t('accessSet') }}</span> }</small> }
                      </a>
                      <button class="btn small" type="button" [attr.aria-label]="i18n.t('fixAccessOf').replace('{table}', box.label)"
                        (click)="openAccess(v.ref.id, box.label)">{{ i18n.t('fix') }}</button>
                    </div>
                  } @else if (box.ref) {
                    <a class="box" [class.open]="box.open" [class.ext]="column.key === 'TARGETS'" [routerLink]="link(box.ref)" [queryParams]="sideways(box.ref)">
                      <span>{{ box.label }} <dl-mark [ref]="box.ref" /></span>@if (box.note) { <small>{{ box.open ? i18n.t('openEnd') : (box.note | name) }}</small> }
                    </a>
                  } @else {
                    <div class="box ext"><span>{{ box.label }}</span>@if (box.note) { <small>{{ box.note }}</small> }</div>
                  }
                }
              </div>
            }
          </div>
        </section>
        @for (end of v.openEnds; track end.type.id) {
          <div class="note warn" role="note">
            <span>{{ i18n.t('openEnd') }}: <dl-ref [ref]="end.type" /> <span class="sub">({{ end.reason | name }})</span></span>
            @if (end.reason === 'UNASSIGNED_TYPE' && end.type.kind === 'TYPE') {
              <button class="btn small" type="button" (click)="openFix(end.type)">{{ i18n.t('fix') }}</button>
            }
          </div>
        }
        @if (v.continuations.length > 0) {
          <section class="card">
            <h2 class="h3">{{ i18n.t('continuations') }}</h2>
            @for (continuation of v.continuations; track $index) {
              <div class="row">
                <span class="row-left"><dl-ref [ref]="continuation.application" [from]="app()" />
                  @for (started of continuation.useCases; track started.id) { → <dl-ref [ref]="started" [from]="app()" /> }</span>
                <span class="sub">{{ continuation.via }} · {{ continuation.certainty }}</span>
              </div>
            }
          </section>
        }
        @if (v.startedBy.length > 0) {
          <section class="card">
            <h2 class="h3">{{ i18n.t('startedBy') }}</h2>
            @for (caller of v.startedBy; track caller.application + caller.id) {
              <div class="row"><span class="row-left">{{ caller.application }} · <dl-ref [ref]="caller" [from]="app()" /></span></div>
            }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .lanes { display: grid; grid-template-columns: repeat(6, minmax(118px, 1fr)); gap: 8px; min-width: 760px; }
    .lane { display: flex; flex-direction: column; gap: 8px; }
    .lane-title, .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; font-weight: 600; }
    .h3 { margin-bottom: 6px; }
    .table-box { display: flex; flex-direction: column; gap: 4px; }
    .table-box .btn { align-self: flex-start; }
    .set { font-weight: 600; color: var(--fg); }`,
})
export class UseCaseView {
  readonly app = input.required<string>();
  readonly id = input.required<string>();
  readonly from = input<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly fix = inject(Fix);
  private readonly access = inject(AccessFix);
  protected readonly view = load(() => ({ app: this.app(), id: this.id() }), ({ app, id }) => this.api.useCase(app, id));
  protected readonly link = routeOf;
  private readonly via = computed<ElementRef | undefined>(() => {
    const from = this.from();
    return from && from !== this.app() ? { kind: 'APPLICATION', application: from, id: from, label: from } : undefined;
  });

  constructor() {
    const page = inject(Page);
    effect(() => {
      const label = this.view.value()?.ref.label ?? this.id();
      page.set([...appCrumbs(this.i18n.t('system'), this.app()),
        { label, link: ['/app', this.app(), 'usecase', this.id()] }], 'helpUseCase', this.view.value()?.files ?? [],
        this.via());
    });
  }

  protected openFix(type: ElementRef): void {
    this.fix.open({ app: type.application ?? this.app(), type: type.id, label: type.label });
  }

  protected openAccess(useCase: string, table: string): void {
    this.access.open({ app: this.app(), useCase, table });
  }

  /** Keeps the way back when a box leads into another application. */
  protected sideways(ref: ElementRef): Record<string, string> {
    return ref.application && ref.application !== this.app() ? { from: this.app() } : {};
  }
}
