import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api/api.service';
import type { ConfigurationView, ModuleProposal, PartConfig, RedundantRow, RuleRow } from '../core/api/types';
import { Fix } from '../core/fix';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { RuleEdit } from '../core/rule-edit';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/**
 * Rules and parts of an application: the pattern rules with how many types each matches and gives its role, rules
 * without hits and rules other rules hide, the single assignments and the parts; every change goes through the panel
 * with preview.
 */
@Component({
  selector: 'dl-configuration',
  imports: [RouterLink, RefLink, ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card head">
          <div>
            <h1 class="title">{{ i18n.t('rulesAndParts') }}</h1>
            <p class="sub mono">{{ v.file }}</p>
          </div>
          <div class="head-actions">
            <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration' }">
              {{ i18n.t('showFile') }}</a>
            <a class="btn small" [routerLink]="['/app', app(), 'analysis']">{{ i18n.t('analysis') }}</a>
          </div>
          <div class="tabs" role="tablist" [attr.aria-label]="i18n.t('rulesAndParts')">
            <button type="button" role="tab" class="btn small" id="tab-file" aria-controls="panel-configuration"
              [attr.aria-selected]="tab() === 'file'" (click)="tab.set('file')">{{ i18n.t('tabFile') }}</button>
            <button type="button" role="tab" class="btn small" id="tab-effective" aria-controls="panel-configuration"
              [attr.aria-selected]="tab() === 'effective'" (click)="tab.set('effective')">{{ i18n.t('tabEffective') }}</button>
          </div>
        </section>

        <div id="panel-configuration" class="stack" role="tabpanel" [attr.aria-labelledby]="'tab-' + tab()">
        @if (tab() === 'effective') {
          @if (effective.problem(); as problem) {
            <dl-problem [problem]="problem" />
          } @else if (effective.value(); as e) {
            <section class="card" aria-labelledby="conventions-title">
              <h2 id="conventions-title" class="h3">{{ i18n.t('conventions') }}</h2>
              <p>{{ i18n.t('profile') }}: <b>{{ e.profile ?? '–' }}</b>
                <small class="sub">({{ e.profileNamed ? i18n.t('profileInFile') : i18n.t('profileRecognised') }}) ·
                  {{ e.profileRoles }} {{ i18n.t('typesWithProfileRole') }}</small></p>
              <div class="scroll-x">
                <table>
                  <thead><tr><th scope="col">{{ i18n.t('convention') }}</th><th scope="col">{{ i18n.t('conventionHolds') }}</th>
                    <th scope="col">{{ i18n.t('decided') }}</th><th scope="col">{{ i18n.t('examples') }}</th></tr></thead>
                  <tbody>
                    @for (row of e.conventions; track row.id) {
                      <tr>
                        <td><code>{{ row.id }}</code></td>
                        <td>@if (row.holds) { {{ i18n.t('on') }} } @else { <span class="tag warn">{{ i18n.t('off') }}</span> }</td>
                        <td>{{ row.decided }}</td>
                        <td><small>{{ row.examples.join(', ') || '–' }}</small></td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
              <p class="sub">{{ i18n.t('conventionsNote') }}</p>
            </section>

            <section class="card" aria-labelledby="redundant-title">
              <h2 id="redundant-title" class="h3">{{ i18n.t('redundantEntries') }} ({{ e.redundant.length }})</h2>
              @for (entry of e.redundant; track entry.section + entry.entry) {
                <div class="row">
                  <span class="row-left"><small class="sub">{{ entry.section }}</small> <code>{{ entry.entry }}</code>
                    <small class="sub">{{ i18n.t('coveredBy') }} <code>{{ entry.coveredBy }}</code></small></span>
                  <span class="actions">
                    @if (removable(v, entry); as rule) {
                      <button class="btn small" type="button" (click)="removeRule(rule)"
                        [attr.aria-label]="i18n.t('removeRule') + ' ' + entry.entry">{{ i18n.t('remove') }}</button>
                    } @else if (entry.type) {
                      <button class="btn small" type="button" (click)="removeEntry(entry.type, entry.entry)"
                        [attr.aria-label]="i18n.t('remove') + ' ' + entry.entry">{{ i18n.t('remove') }}</button>
                    } @else {
                      <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration', at: anchor(entry) }"
                        [attr.aria-label]="i18n.t('inFile') + ' ' + entry.entry">{{ i18n.t('inFile') }}</a>
                    }
                  </span>
                </div>
              } @empty { <p class="sub">{{ i18n.t('noRedundantEntries') }}</p> }
            </section>

            <section class="card" aria-labelledby="added-title">
              <h2 id="added-title" class="h3">{{ i18n.t('addedEntries') }} ({{ e.added.length }})</h2>
              @for (entry of e.added; track entry.section + entry.entry) {
                <div class="row"><span class="row-left"><small class="sub">{{ entry.section }}</small> <code>{{ entry.entry }}</code>
                  <small class="sub">{{ i18n.t('fromConvention') }} <code>{{ entry.convention }}</code></small></span></div>
              } @empty { <p class="sub">–</p> }
            </section>
          } @else {
            <p class="sub" role="status">{{ i18n.t('readingTypes') }}</p>
            <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
          }
        } @else {

        <section class="card" aria-labelledby="rules-title">
          <div class="section-head">
            <h2 id="rules-title" class="h3">{{ i18n.t('rules') }} ({{ v.rules.length }})</h2>
            <button class="btn small" type="button" (click)="newRule()">{{ i18n.t('newRule') }} …</button>
          </div>
          <div class="scroll-x">
            <table>
              <thead><tr>
                <th scope="col">#</th><th scope="col">{{ i18n.t('ruleId') }}</th><th scope="col">{{ i18n.t('rulePattern') }}</th>
                <th scope="col">{{ i18n.t('ruleCondition') }}</th><th scope="col">{{ i18n.t('role') }}</th>
                <th scope="col">{{ i18n.t('rulePriority') }}</th><th scope="col">{{ i18n.t('matches') }}</th>
                <th scope="col"><span class="visually-hidden">{{ i18n.t('actions') }}</span></th>
              </tr></thead>
              <tbody>
                @for (rule of v.rules; track rule.index) {
                  <tr>
                    <td>{{ rule.index + 1 }}</td>
                    <td><code>{{ rule.id ?? '–' }}</code></td>
                    <td><code>{{ rule.pattern }}</code></td>
                    <td>{{ condition(rule) }}</td>
                    <td><b>{{ rule.ignore ? 'IGNORE' : rule.roles.join(', ') }}</b>@if (rule.query) { <small class="sub"> query</small> }</td>
                    <td>{{ rule.priority }}</td>
                    <td>{{ rule.effective }} / {{ rule.hits }}
                      @for (mark of rule.marks; track mark) { <span class="tag warn">{{ mark === 'NO_HITS' ? i18n.t('withoutHits') : i18n.t('shadowed') }}</span> }</td>
                    <td class="actions">
                      @if (rule.id) {
                        <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration', at: 'rule:' + rule.id }"
                          [attr.aria-label]="i18n.t('inFile') + ' ' + rule.id">{{ i18n.t('inFile') }}</a>
                      }
                      <button class="btn small" type="button" (click)="changeRule(rule)" [attr.aria-label]="i18n.t('changeRule') + ' ' + (rule.id ?? rule.index + 1)">{{ i18n.t('change') }}</button>
                      <button class="btn small" type="button" (click)="removeRule(rule)" [attr.aria-label]="i18n.t('removeRule') + ' ' + (rule.id ?? rule.index + 1)">{{ i18n.t('remove') }}</button>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="8" class="sub">{{ i18n.t('noRules') }}</td></tr>
                }
              </tbody>
            </table>
          </div>
          <p class="sub">{{ i18n.t('rulesNote') }}</p>
        </section>

        <section class="card" aria-labelledby="entries-title">
          <h2 id="entries-title" class="h3">{{ i18n.t('entries') }} ({{ v.entries.length }})</h2>
          @for (entry of v.entries; track entry.type.id) {
            <div class="row">
              <span class="row-left"><dl-ref [ref]="entry.type" /> <b>{{ entry.ignore ? 'IGNORE' : entry.roles.join(', ') }}</b></span>
              <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration', at: 'class:' + entry.type.id }"
                [attr.aria-label]="i18n.t('inFile') + ' ' + entry.type.label">{{ i18n.t('inFile') }}</a>
              <button class="btn small" type="button" (click)="fixEntry(entry.type.id, entry.type.label)" [attr.aria-label]="i18n.t('changeAssignment') + ' ' + entry.type.label">{{ i18n.t('change') }}</button>
            </div>
          } @empty { <p class="sub">–</p> }
        </section>

        <section class="card" aria-labelledby="parts-title">
          <div class="section-head">
            <h2 id="parts-title" class="h3">{{ i18n.t('parts') }} ({{ v.parts.length }})@if (v.partitionKind) { · {{ v.partitionKind }} }</h2>
            <button class="btn small" type="button" (click)="newPart()">{{ i18n.t('newPart') }} …</button>
          </div>
          @for (part of v.parts; track part.name) {
            <div class="row">
              <span class="row-left"><b>{{ part.name }}</b>
                <a class="btn small" [routerLink]="['/app', app(), 'files']" [queryParams]="{ file: 'configuration', at: 'part:' + part.name }"
                  [attr.aria-label]="i18n.t('inFile') + ' ' + part.name">{{ i18n.t('inFile') }}</a>
                @if (part.packages.length > 0) { <code>{{ part.packages.join(', ') }}</code> }
                @if (part.modules.length > 0) { <small class="sub">{{ i18n.t('partModules') }}: <code>{{ part.modules.join(', ') }}</code></small> }
                @if (part.aggregates.length > 0) { <small class="sub">{{ i18n.t('aggregates') }}: {{ part.aggregates.join(', ') }}</small> }
                <span class="sub">· {{ part.types }} {{ i18n.t('types') }}</span></span>
              <span class="actions">
                <button class="btn small" type="button" (click)="changePart(part)" [attr.aria-label]="i18n.t('changePart') + ' ' + part.name">{{ i18n.t('change') }}</button>
                <button class="btn small" type="button" [disabled]="part.related" [title]="part.related ? i18n.t('rejectPartInUse') : ''" (click)="removePart(part)" [attr.aria-label]="i18n.t('removePart') + ' ' + part.name">{{ i18n.t('remove') }}</button>
              </span>
            </div>
          } @empty { <p class="sub">{{ i18n.t('noParts') }}</p> }
        </section>

        @if (v.moduleProposals.length > 0) {
          <section class="card" aria-labelledby="proposals-title">
            <h2 id="proposals-title" class="h3">{{ i18n.t('moduleProposals') }} ({{ v.moduleProposals.length }})</h2>
            <p class="sub">{{ i18n.t('moduleProposalsNote') }}</p>
            @for (proposal of v.moduleProposals; track proposal.name) {
              <div class="row">
                <span class="row-left"><b>{{ proposal.name }}</b>
                  @if (proposal.common) { <span class="tag">{{ i18n.t('sharedKernel') }}</span> }
                  <code>{{ proposal.modules.join(', ') }}</code>
                  <span class="sub">· {{ proposal.types }} {{ i18n.t('types') }}</span>
                  <small class="sub">{{ proposal.reason }}</small></span>
                <button class="btn small" type="button" (click)="adoptProposal(proposal)" [attr.aria-label]="i18n.t('adoptPart') + ' ' + proposal.name">{{ i18n.t('adopt') }}</button>
              </div>
            }
          </section>
        }
        }
        </div>
      </div>
    } @else {
      <p class="sub" role="status">{{ i18n.t('readingTypes') }}</p>
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .head, .section-head { display: flex; justify-content: space-between; gap: 12px; align-items: flex-start; flex-wrap: wrap; }
    .head-actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th { text-align: left; font-weight: 600; color: var(--muted); padding: 6px 8px; border-bottom: 1px solid var(--line); }
    td { padding: 6px 8px; border-bottom: 1px solid var(--line); vertical-align: top; }
    .actions { white-space: nowrap; display: flex; gap: 6px; align-items: center; }
    .tag { margin-left: 4px; }
    .tabs { display: flex; gap: 6px; margin-top: 10px; }
    .tabs [aria-selected=true] { border-color: var(--accent); }`,
})
export class ConfigurationPage {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly edit = inject(RuleEdit);
  private readonly fix = inject(Fix);
  protected readonly view = load(() => this.app(), (app) => this.api.configuration(app));
  /** The tab chosen by the user: the file with rules and parts, or what holds in a run besides it. */
  protected readonly tab = signal<'file' | 'effective'>('file');
  protected readonly effective = load(() => (this.tab() === 'effective' ? this.app() : null),
    (app) => (app ? this.api.effectiveConfiguration(app) : Promise.resolve(undefined)));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('rulesAndParts'), link: ['/app', this.app(), 'rules'] }], 'helpRules'));
  }

  protected condition(rule: RuleRow): string {
    const parts = [rule.kind, rule.nameSuffix ? '*' + rule.nameSuffix : null, rule.supertype ? '⊂ ' + rule.supertype
      : null].filter((part) => !!part);
    return parts.length > 0 ? parts.join(' · ') : '–';
  }

  protected newRule(): void {
    this.edit.open({ app: this.app(), kind: 'ADD_RULE' });
  }

  protected changeRule(rule: RuleRow): void {
    this.edit.open({ app: this.app(), kind: 'CHANGE_RULE', index: rule.index, rule: this.input(rule) });
  }

  protected removeRule(rule: RuleRow): void {
    this.edit.open({ app: this.app(), kind: 'REMOVE_RULE', index: rule.index, rule: this.input(rule) });
  }

  /** A covered rule of the file can be removed through the panel; other entries are shown in the file. */
  protected removable(view: ConfigurationView, entry: RedundantRow): RuleRow | undefined {
    return entry.section === 'rules' ? view.rules.find((rule) => rule.id === entry.entry) : undefined;
  }

  protected anchor(entry: RedundantRow): string {
    return entry.section === 'classes' ? 'class:' + entry.entry : entry.section === 'partitions'
      ? 'part:' + entry.entry.split(':')[0] : entry.section;
  }

  protected newPart(): void {
    this.edit.open({ app: this.app(), kind: 'ADD_PART' });
  }

  protected changePart(part: PartConfig): void {
    this.edit.open({ app: this.app(), kind: 'CHANGE_PART', part: part.name, packages: part.packages,
      description: part.description, modules: part.modules });
  }

  protected adoptProposal(proposal: ModuleProposal): void {
    this.edit.open({ app: this.app(), kind: 'ADD_PART', name: proposal.name, modules: proposal.modules,
      common: proposal.common });
  }

  protected removePart(part: PartConfig): void {
    this.edit.open({ app: this.app(), kind: 'REMOVE_PART', part: part.name });
  }

  /** Opens the panel with removing the single assignment chosen; the preview shows the line that goes. */
  protected removeEntry(type: string, label: string): void {
    this.fix.open({ app: this.app(), type, label, remove: true });
  }

  protected fixEntry(type: string, label: string): void {
    this.fix.open({ app: this.app(), type, label });
  }

  private input(rule: RuleRow) {
    return { id: rule.id, pattern: rule.pattern, kind: rule.kind, nameSuffix: rule.nameSuffix,
      supertype: rule.supertype, roles: rule.roles, priority: rule.priority, query: rule.query, ignore: rule.ignore };
  }
}
