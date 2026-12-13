import { Component, computed, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { ElementRef } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { Fix } from '../core/fix';
import { Runs } from '../core/runs';
import { NamePipe } from '../ui/format';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { PerformedSteps } from '../ui/performed-steps';
import { SourceCode } from '../ui/source-code';

/** One type: its roles with their source and the place that takes effect, where it occurs, relations, code. */
@Component({
  selector: 'dl-type',
  imports: [RouterLink, RefLink, ProblemNote, NamePipe, SourceCode, PerformedSteps],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }}</h1>
          <p class="sub mono">{{ v.ref.id }}</p>
          <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'export', find: v.ref.id }">
            {{ i18n.t('showInExport') }}</a>
          <dl-performed-steps [app]="app()" [id]="v.ref.id" />
        </section>
        <div class="grid2">
          <section class="card">
            <h2 class="h3">{{ i18n.t('assignment') }}</h2>
            <dl class="kv">
              @for (role of v.roles; track role.role) {
                <dt>{{ i18n.t('role') }}</dt><dd><b>{{ role.role }}</b> <span class="sub">({{ role.family }})</span></dd>
                <dt>{{ i18n.t('source') }}</dt><dd>{{ role.sourceKind | name }}</dd>
                @if (role.sourceRef) { <dt>{{ i18n.t('rule') }}</dt><dd><code>{{ role.sourceRef }}</code>
                  @if (role.sourceKind === 'YAML_RULE' || role.sourceKind === 'YAML_CLASS') {
                    <a class="btn small" [routerLink]="['/app', app(), 'files']"
                      [queryParams]="{ file: 'configuration', at: role.sourceKind === 'YAML_RULE' ? 'rule:' + role.sourceRef : 'class:' + v.ref.id }">{{ i18n.t('inFile') }}</a>
                  }</dd> }
                @if (detailText(role.details); as details) { <dt>{{ i18n.t('details') }}</dt><dd>{{ details }}</dd> }
                @if (role.overruled.length > 0) { <dt>{{ i18n.t('overruled') }}</dt><dd>{{ role.overruled.join(', ') }}</dd> }
              } @empty {
                <dt>{{ i18n.t('role') }}</dt><dd><b>{{ i18n.t('noRole') }}</b></dd>
              }
              <dt>{{ i18n.t('layer') }}</dt><dd>{{ v.layer ?? '–' }}</dd>
              <dt>{{ i18n.t('module') }}</dt><dd>{{ v.module ?? '–' }}</dd>
              <dt>{{ i18n.t('part') }}</dt><dd>@if (v.part) { <dl-ref [ref]="v.part" />
                @if (v.partBasis) { <small class="sub"> · {{ i18n.t(partBasisKey(v.partBasis)) }}</small> } } @else { – }</dd>
            </dl>
            <div class="actions">
              <button class="btn small" type="button" [disabled]="!v.editable" (click)="openFix(v.ref)">
                {{ v.roles.length === 0 || v.findings.length > 0 ? i18n.t('fix') : i18n.t('changeAssignment') }}
              </button>
              @if (runs.pending().has(app())) { <span class="tag new">{{ i18n.t('pendingTag') }}</span> }
            </div>
            @if (!v.editable) { <p class="note info">{{ i18n.t('codeRole') }}</p> }
            @for (finding of v.findings; track $index) {
              <p class="note warn"><span class="tag warn">{{ finding.code }}</span> {{ finding.message }}</p>
            }
          </section>
          <section class="card">
            <h2 class="h3">{{ i18n.t('occursIn') }}</h2>
            @for (occurrence of v.useCases; track occurrence.useCase.id) {
              <div class="row"><dl-ref [ref]="occurrence.useCase" /><span class="sub">{{ occurrence.layer | name }}</span></div>
            } @empty { <p class="sub">–</p> }
            <h2 class="h3 gap">{{ i18n.t('typeRelations') }}</h2>
            @for (relation of v.relations; track $index) {
              <div class="row">
                <span class="row-left">{{ relation.outgoing ? '→' : '←' }} <dl-ref [ref]="relation.other" /></span>
                <span class="sub">{{ relation.kind }}@if (relation.label) { · {{ relation.label }} }</span>
              </div>
            } @empty { <p class="sub">–</p> }
          </section>
        </div>
        <section class="card">
          @if (v.source.available) {
            <dl-source-code [app]="app()" [id]="v.ref.id" [auto]="true" />
          } @else {
            <h2 class="h3">{{ i18n.t('code') }}</h2>
            <p class="sub">{{ i18n.t('noSource') }}: {{ v.source.reason === 'NO_PROJECT' ? i18n.t('noSourceNoProject') : i18n.t('noSourceNotFound') }}</p>
          }
        </section>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .gap { margin-top: 14px; }
    .note { margin: 12px 0 0; }
    .actions { display: flex; gap: 8px; align-items: center; margin-top: 12px; flex-wrap: wrap; }`,
})
export class TypeView {
  readonly app = input.required<string>();
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly fix = inject(Fix);
  protected readonly runs = inject(Runs);
  protected readonly view = load(() => ({ app: this.app(), id: this.id() }), ({ app, id }) => this.api.type(app, id));
  private readonly label = computed(() => this.view.value()?.ref.label ?? this.id());

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.label(), link: ['/app', this.app(), 'type', this.id()] }], 'helpType',
      this.view.value()?.files ?? []));
  }

  protected openFix(ref: ElementRef): void {
    this.fix.open({ app: this.app(), type: ref.id, label: ref.label });
  }

  /** The label of the basis of a part, e.g. „aus Paket je Teil“ for PACKAGE. */
  protected partBasisKey(basis: string): TextKey {
    return ('partBasis' + basis.charAt(0) + basis.slice(1).toLowerCase()) as TextKey;
  }

  protected detailText(details: Record<string, string>): string {
    return Object.entries(details).map(([key, value]) => `${key}: ${value}`).join(', ');
  }
}
