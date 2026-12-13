import { Component, computed, effect, inject } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import type { DiagramEdge, ElementRef } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { Graph } from '../ui/graph';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/** Texts of the lines the server names by their kind; a message keeps its name. */
const EDGE_LABELS: Record<string, TextKey> = { call: 'processMapStarts', performs: 'processMapPerforms', calls: 'processMapCalls' };

/**
 * The process map of the system: a column per application with its processes, the applications performing their
 * steps and those they call, and the processes started and reached by messages.
 */
@Component({
  selector: 'dl-process-map',
  imports: [Graph, ProblemNote, RefLink],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <section class="card">
        <h1 class="title">{{ i18n.t('processMap') }}</h1>
        @if (v.processes.length === 0) {
          <p class="sub">{{ i18n.t('processMapNone') }}</p>
        } @else {
          <p class="sub">{{ i18n.t('processMapIntro') }}</p>
          <dl-graph [nodes]="v.nodes" [edges]="edges()" [label]="i18n.t('processMap')" direction="RIGHT" />
        }
      </section>
      @if (v.processes.length > 0) {
        <section class="card scroll-x">
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('processMapProcess') }}</th><th scope="col">{{ i18n.t('processMapPerformedBy') }}</th>
              <th scope="col">{{ i18n.t('processMapReaches') }}</th><th scope="col">{{ i18n.t('processMapStartsColumn') }}</th>
              <th scope="col">{{ i18n.t('processMapMessages') }}</th><th scope="col">{{ i18n.t('processMapDelivered') }}</th></tr></thead>
            <tbody>
              @for (row of v.processes; track row.process.application + row.process.id) {
                <tr>
                  <td><dl-ref [ref]="row.process" /><span class="sub key">{{ row.process.application }}</span>
                    @if (!row.deployed) { <br><span class="sub">{{ i18n.t('processMapNotDeployed') }}</span> }</td>
                  <td>@for (ref of row.performers; track ref.id; let last = $last) { <dl-ref [ref]="ref" />@if (!last) {, } } @empty { – }</td>
                  <td>@for (ref of row.reached; track ref.id; let last = $last) { <dl-ref [ref]="ref" />@if (!last) {, } } @empty { – }</td>
                  <td>@for (start of counted(row.starts, startKey); track start.key) { <dl-ref [ref]="start.item" />@if (start.count > 1) { <span class="sub key">×{{ start.count }}</span> }<br> }
                    @for (name of counted(row.missing, same); track name.key) { <span class="warn mono">{{ name.item }}</span><span class="sub key">@if (name.count > 1) {×{{ name.count }} }({{ i18n.t('processMapMissing') }})</span><br> }
                    @if (row.starts.length === 0 && row.missing.length === 0) { – }</td>
                  <td>@for (message of row.messages; track message.message + message.target.id) {
                      <span class="mono">{{ message.message }}</span> → <dl-ref [ref]="message.target" />
                      <span class="sub">({{ message.basis === 'code' ? i18n.t('processMapByCode') : i18n.t('processMapByModel') }})</span><br>
                    } @empty { – }</td>
                  <td>@for (ref of row.deliveries; track ref.id; let last = $last) { <dl-ref [ref]="ref" />@if (!last) {, } } @empty { – }</td>
                </tr>
              }
            </tbody>
          </table>
        </section>
      }
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `.title { font-size: 20px; margin-bottom: 8px; } .key { margin-left: 6px; }`,
})
export class ProcessMapPage {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => 'all', () => this.api.processMap());
  /** The lines with their texts in the language of the interface. */
  protected readonly edges = computed<DiagramEdge[]>(() => (this.view.value()?.edges ?? []).map((edge) => {
    const key = edge.label ? EDGE_LABELS[edge.label] : undefined;
    return key ? { ...edge, label: this.i18n.t(key) } : edge;
  }));

  /** Key of a started process: a call activity per call starts the same process more than once. */
  protected readonly startKey = (ref: ElementRef): string => (ref.application ?? '') + '/' + ref.id;
  protected readonly same = (name: string): string => name;

  /** The distinct items in their order, each with how often it occurs. */
  protected counted<T>(items: readonly T[], key: (item: T) => string): { key: string; item: T; count: number }[] {
    const byKey = new Map<string, { key: string; item: T; count: number }>();
    for (const item of items) {
      const k = key(item);
      const entry = byKey.get(k);
      if (entry) entry.count++;
      else byKey.set(k, { key: k, item, count: 1 });
    }
    return [...byKey.values()];
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('processMap'), link: ['/processes'] }], 'helpProcessMap', []));
  }
}
