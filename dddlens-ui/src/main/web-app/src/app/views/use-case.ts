import { Component, DestroyRef, ElementRef as DomRef, computed, effect, inject, input, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { ElementRef, UseCaseLink } from '../core/api/types';
import { AccessFix } from '../core/access-fix';
import { Fix } from '../core/fix';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { routeOf } from '../core/routes';
import { NamePipe } from '../ui/format';
import { HandoverWays } from '../ui/handover-ways';
import { ProblemNote } from '../ui/problem-note';
import { MarkTag } from '../ui/mark';
import { RefLink } from '../ui/ref-link';
import { PerformedSteps } from '../ui/performed-steps';
import { SourceCode } from '../ui/source-code';

/** A line between two boxes, as a path of the drawing over the columns. */
interface Line { d: string; via: boolean; }

/**
 * A use case as a path through the layers, from its callers to its targets, with lines for who calls whom and the
 * calls below, each with the code at the call.
 */
@Component({
  selector: 'dl-use-case',
  imports: [RouterLink, RefLink, ProblemNote, NamePipe, MarkTag, SourceCode, HandoverWays, PerformedSteps],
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
          <dl-performed-steps [app]="app()" [id]="v.ref.id" [useCase]="true" />
        </section>
        <section class="card scroll-x" [attr.aria-label]="i18n.t('useCase')">
          <div class="path" #path>
            @if (paths().length > 0) {
              <svg class="links" [attr.width]="size().width" [attr.height]="size().height" role="img"
                [attr.aria-label]="i18n.t('useCaseLines')">
                <defs>
                  <marker id="use-case-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
                    <path d="M 0 0 L 10 5 L 0 10 z" class="head" />
                  </marker>
                </defs>
                @for (line of paths(); track $index) {
                  <path [attr.d]="line.d" class="line" [class.via]="line.via" marker-end="url(#use-case-arrow)" />
                }
              </svg>
            }
            <div class="lanes">
              @for (column of v.columns; track column.key) {
                <div class="lane">
                  <h2 class="lane-title">{{ column.key | name }}</h2>
                  @for (box of column.boxes; track $index) {
                    @if (box.ref && column.key === 'TARGETS' && box.ref.kind === 'TABLE') {
                      <div class="table-box">
                        <a class="box ext" [attr.data-box]="key(box.ref)" [routerLink]="link(box.ref)" [queryParams]="sideways(box.ref)">
                          <span>{{ box.label }} <dl-mark [ref]="box.ref" /></span>
                          @if (box.note) { <small>{{ box.note | name }}@if (box.configured) { · <span class="set">{{ i18n.t('accessSet') }}</span> }</small> }
                        </a>
                        <button class="btn small" type="button" [attr.aria-label]="i18n.t('fixAccessOf').replace('{table}', box.label)"
                          (click)="openAccess(v.ref.id, box.label)">{{ i18n.t('fix') }}</button>
                      </div>
                    } @else if (box.ref) {
                      <a class="box" [attr.data-box]="key(box.ref)" [class.open]="box.open" [class.ext]="column.key === 'TARGETS'" [routerLink]="link(box.ref)" [queryParams]="sideways(box.ref)">
                        <span>{{ box.label }} <dl-mark [ref]="box.ref" /></span>@if (box.note) { <small>{{ box.open ? i18n.t('openEnd') : (box.note | name) }}</small> }
                      </a>
                    } @else {
                      <div class="box ext"><span>{{ box.label }}</span>@if (box.note) { <small>{{ box.note }}</small> }</div>
                    }
                  }
                </div>
              }
            </div>
          </div>
        </section>
        @if (v.calls.length > 0) {
          <section class="card scroll-x">
            <h2 class="h3">{{ i18n.t('calls') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('calls') }}</th><th scope="col">{{ i18n.t('line') }}</th>
                <th scope="col"><span class="visually-hidden">{{ i18n.t('code') }}</span></th></tr></thead>
              <tbody>
                @for (call of v.calls; track $index) {
                  <tr>
                    <td><dl-ref [ref]="call.from" />@if (call.method) {.<span class="mono">{{ call.method }}</span>} →
                      <dl-ref [ref]="call.to" />.<span class="mono">{{ call.called }}</span></td>
                    <td class="mono">{{ call.line > 0 ? call.line : '–' }}</td>
                    <td><button class="btn small" type="button" [attr.aria-expanded]="openCall() === $index"
                        (click)="toggleCall($index)">{{ i18n.t('code') }}</button></td>
                  </tr>
                  @if (openCall() === $index) {
                    <tr class="excerpt"><td colspan="3">
                      <dl-source-code [app]="call.from.application ?? app()" [id]="call.from.id"
                        [line]="call.line > 0 ? call.line : undefined" [auto]="true" [excerpt]="true" [heading]="false" />
                    </td></tr>
                  }
                }
              </tbody>
            </table>
          </section>
        }
        @for (end of v.openEnds; track end.type.id) {
          <div class="note warn" role="note">
            <span>{{ i18n.t('openEnd') }}: <dl-ref [ref]="end.type" /> <span class="sub">({{ end.reason | name }})</span></span>
            @if (end.reason === 'UNASSIGNED_TYPE' && end.type.kind === 'TYPE') {
              <button class="btn small" type="button" (click)="openFix(end.type)">{{ i18n.t('fix') }}</button>
            }
          </div>
        }
        <dl-handover-ways [ways]="v.ways" />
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
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .path { position: relative; min-width: 760px; }
    .links { position: absolute; inset: 0; pointer-events: none; overflow: visible; }
    .line { fill: none; stroke: var(--muted); stroke-width: 1.4; }
    .line.via { stroke-dasharray: 5 4; }
    .head { fill: var(--muted); }
    .lanes { position: relative; display: grid; grid-template-columns: repeat(6, minmax(118px, 1fr)); column-gap: 28px; row-gap: 8px; }
    .excerpt td { background: var(--bg); }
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

  private readonly pathFrame = viewChild<DomRef<HTMLElement>>('path');
  /** The lines between the boxes, measured after the columns are laid out. */
  protected readonly paths = signal<Line[]>([]);
  protected readonly size = signal({ width: 0, height: 0 });
  /** The call whose code is open. */
  protected readonly openCall = signal<number | undefined>(undefined);

  constructor() {
    const page = inject(Page);
    effect(() => {
      const label = this.view.value()?.ref.label ?? this.id();
      page.set([...appCrumbs(this.i18n.t('system'), this.app()),
        { label, link: ['/app', this.app(), 'usecase', this.id()] }], 'helpUseCase', this.view.value()?.files ?? [],
        this.via());
    });
    // the lines follow the boxes: measured once the columns are drawn and again whenever their size changes
    const resized = typeof ResizeObserver === 'undefined' ? undefined : new ResizeObserver(() => this.measure());
    effect(() => {
      const frame = this.pathFrame()?.nativeElement;
      this.view.value();
      this.openCall.set(undefined);
      if (frame) {
        resized?.disconnect();
        resized?.observe(frame);
        requestAnimationFrame(() => this.measure());
      } else {
        this.paths.set([]);
      }
    });
    inject(DestroyRef).onDestroy(() => resized?.disconnect());
  }

  /** The key a box is found by: kind and id of what it shows. */
  protected key(ref: ElementRef): string {
    return ref.kind + ':' + ref.id;
  }

  protected toggleCall(index: number): void {
    this.openCall.set(this.openCall() === index ? undefined : index);
  }

  /** Draws each link from the side of its box that faces the other box; within one column it bends to the right. */
  private measure(): void {
    const frame = this.pathFrame()?.nativeElement;
    const view = this.view.value();
    if (!frame || !view) {
      return;
    }
    const origin = frame.getBoundingClientRect();
    const rect = (ref: ElementRef): DOMRect | undefined => frame
      .querySelector<HTMLElement>(`[data-box="${CSS.escape(this.key(ref))}"]`)?.getBoundingClientRect();
    const lines: Line[] = [];
    for (const link of view.links as UseCaseLink[]) {
      const a = rect(link.from);
      const b = rect(link.to);
      if (!a || !b) {
        continue;
      }
      const y1 = a.top + a.height / 2 - origin.top;
      const y2 = b.top + b.height / 2 - origin.top;
      let d: string;
      if (b.left >= a.right - 1) {
        const x1 = a.right - origin.left;
        const x2 = b.left - origin.left;
        const bend = Math.max(12, (x2 - x1) / 2);
        d = `M ${x1} ${y1} C ${x1 + bend} ${y1}, ${x2 - bend} ${y2}, ${x2} ${y2}`;
      } else if (b.right <= a.left + 1) {
        const x1 = a.left - origin.left;
        const x2 = b.right - origin.left;
        const bend = Math.max(12, (x1 - x2) / 2);
        d = `M ${x1} ${y1} C ${x1 - bend} ${y1}, ${x2 + bend} ${y2}, ${x2} ${y2}`;
      } else {
        // within one column: the farther apart the boxes, the wider the bend, so that the lines stay apart
        const x1 = a.right - origin.left;
        const x2 = b.right - origin.left;
        const bend = 14 + Math.min(70, Math.abs(y2 - y1) / 6);
        d = `M ${x1} ${y1} C ${x1 + bend} ${y1}, ${x2 + bend} ${y2}, ${x2} ${y2}`;
      }
      lines.push({ d, via: link.viaInterface });
    }
    this.size.set({ width: frame.scrollWidth, height: frame.scrollHeight });
    this.paths.set(lines);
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
