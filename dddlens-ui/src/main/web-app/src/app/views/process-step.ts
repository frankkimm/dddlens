import { Component, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { SourceCode } from '../ui/source-code';
import { StepCalls } from '../ui/step-calls';

/**
 * One step of a process: its work type, its performers with their code, and per performer the chain into the use
 * cases, the ports, the adapters behind them and the endpoints at the end, each one click away.
 */
@Component({
  selector: 'dl-process-step',
  imports: [ProblemNote, RefLink, RouterLink, SourceCode, StepCalls],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="mono sub">{{ element() }}</span></h1>
          <p class="sub">{{ i18n.t('processStep') }} · {{ v.element.kind }} ·
            <a [routerLink]="['/app', app(), 'process', id(), 'element', element()]">{{ v.process.label }}</a></p>
          @if (v.element.workType) { <p>{{ i18n.t('workTypes') }}: <span class="mono">{{ v.element.workType }}</span></p> }
          @for (companion of v.element.companions; track companion) { <p class="mono">{{ companion }}</p> }
          @for (detail of v.element.details; track detail) { <p class="mono">{{ detail }}</p> }
          @if (v.element.called; as called) { <p>{{ i18n.t('processCalled') }}: <dl-ref [ref]="called" /></p> }
          <dl-step-calls [calls]="v.element.calls" />
          @for (performer of v.element.performers; track $index) {
            <p>{{ i18n.t('processPerformers') }}: <dl-ref [ref]="performer.type" />@if (performer.method) {
              <span class="mono">.{{ performer.method }}()</span> } ({{ performer.basis }})
              @if (performer.application !== app()) { · {{ performer.application }} }
              @if (performer.constant; as constant) { · {{ i18n.t('processConstant') }} <dl-ref [ref]="constant" /> }</p>
          } @empty {
            @if (v.element.needsCode) { <p class="warn">{{ i18n.t('processNoPerformer') }}</p> }
          }
        </section>
        @for (chain of v.chains; track $index) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processChain') }}: <dl-ref [ref]="chain.performer" /></h2>
            @if (chain.useCases.length === 0) {
              <p class="sub">{{ i18n.t('processChainNone') }}</p>
            } @else {
              <ol class="chain">
                <li><span class="sub">{{ i18n.t('useCases') }}</span>
                  @for (ref of chain.useCases; track ref.id) { <dl-ref [ref]="ref" /> }</li>
                @if (chain.ports.length > 0) {
                  <li><span class="sub">{{ i18n.t('processPorts') }}</span>
                    @for (ref of chain.ports; track ref.id) { <dl-ref [ref]="ref" /> }</li>
                }
                @if (chain.adapters.length > 0) {
                  <li><span class="sub">{{ i18n.t('processAdapters') }}</span>
                    @for (ref of chain.adapters; track ref.id) { <dl-ref [ref]="ref" /> }</li>
                }
                @if (chain.endpoints.length > 0) {
                  <li><span class="sub">{{ i18n.t('processEndpoints') }}</span>
                    @for (ref of chain.endpoints; track ref.kind + ref.id) { <dl-ref [ref]="ref" /> }</li>
                }
              </ol>
            }
            <dl-source-code [app]="app()" [id]="chain.performer.id" [line]="chain.line > 0 ? chain.line : undefined" />
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }
    .warn { color: var(--warn); }
    .chain { display: flex; flex-wrap: wrap; gap: 8px 24px; list-style: none; padding: 0; margin: 0 0 12px; }
    .chain li { display: flex; flex-direction: column; gap: 4px; position: relative; }
    .chain li + li::before { content: '→'; position: absolute; left: -18px; top: 0; color: var(--muted); }`,
})
export class ProcessStepPage {
  readonly app = input.required<string>();
  /** Key of the process. */
  readonly id = input.required<string>();
  /** Identifier of the element. */
  readonly element = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => [this.app(), this.id(), this.element()] as const,
    ([app, id, element]) => this.api.processStep(app, id, element));

  constructor() {
    const page = inject(Page);
    effect(() => {
      const v = this.view.value();
      page.set([{ label: this.app(), link: ['/app', this.app()] },
        { label: this.i18n.t('processes'), link: ['/app', this.app(), 'processes'] },
        { label: v?.process.label ?? this.id(), link: ['/app', this.app(), 'process', this.id()] },
        { label: v?.ref.label ?? this.element(), link: ['/app', this.app(), 'process', this.id(), 'step', this.element()] }],
      'helpProcess', []);
    });
  }
}
