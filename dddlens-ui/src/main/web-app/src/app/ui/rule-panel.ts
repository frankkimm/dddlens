import { A11yModule } from '@angular/cdk/a11y';
import { Component, HostListener, computed, effect, inject, signal, untracked } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { Problem, RuleChangeResult, RuleRequest } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { RuleEdit, RuleTarget } from '../core/rule-edit';
import { Runs } from '../core/runs';
import { Excerpt } from './excerpt';

/** Roles a rule can give, as the configuration names them. */
const ROLES = ['AGGREGATE_ROOT', 'ENTITY', 'VALUE_OBJECT', 'IDENTITY', 'DOMAIN_EVENT', 'REPOSITORY', 'DOMAIN_SERVICE',
  'APPLICATION_SERVICE', 'DOMAIN_COMMAND', 'READ_MODEL', 'QUERY_HANDLER', 'OUTBOUND_SERVICE', 'APPLICATION_MODEL',
  'PRIMARY_PORT', 'SECONDARY_PORT', 'PRIMARY_ADAPTER', 'SECONDARY_ADAPTER'];
const KINDS = ['class', 'abstract', 'interface', 'record', 'enum', 'annotation'];
/** How many types each list of the preview names before "and n more". */
const SHOWN = 12;

const REJECTIONS: Record<string, TextKey> = {
  NO_PATTERN: 'rejectNoPattern', NO_ROLE: 'rejectNoRole', CONFLICTING_ROLES: 'rejectConflictingRoles',
  DUPLICATE_ID: 'rejectDuplicateId', UNKNOWN_RULE: 'rejectUnknownRule', NO_NAME: 'rejectNoName',
  DUPLICATE_PART: 'rejectDuplicatePart', NO_PACKAGES: 'rejectNoPackages', PART_IN_USE: 'rejectPartInUse',
  UNKNOWN_PART: 'rejectUnknownPart', UNKNOWN_ROLE: 'rejectUnknownRole',
};
const REASONS: Record<string, TextKey> = { CODE: 'reasonCode', SINGLE_ENTRY: 'reasonEntry', SHADOWED: 'reasonShadowed' };

/**
 * The panel for pattern rules and parts: the change as a form, and before saving a preview of the types it matches,
 * whose role or part changes and where it does not take effect, with the change of the file.
 */
@Component({
  selector: 'dl-rule-panel',
  imports: [A11yModule, Excerpt],
  template: `
    @if (edit.target(); as target) {
      <div class="backdrop" (click)="edit.close()" aria-hidden="true"></div>
      <aside class="panel" role="dialog" aria-modal="true" aria-labelledby="rule-title" cdkTrapFocus
        [cdkTrapFocusAutoCapture]="true">
        <header class="panel-head">
          <h2 id="rule-title">{{ title(target) }}</h2>
          <button class="btn small" type="button" (click)="edit.close()">{{ i18n.t('close') }}</button>
        </header>
        @if (isRule(target)) {
          @if (target.kind === 'REMOVE_RULE') {
            <p>{{ i18n.t('removeRuleNote') }} <code>{{ ruleText() }}</code></p>
          } @else {
            <div class="form">
              <label for="r-id">{{ i18n.t('ruleId') }}</label>
              <input id="r-id" class="field" [value]="id()" (input)="id.set(value($event))">
              <label for="r-pattern">{{ i18n.t('rulePattern') }}</label>
              <input id="r-pattern" class="field" [value]="pattern()" (input)="pattern.set(value($event))" placeholder="domain..">
              <label for="r-kind">{{ i18n.t('ruleKind') }}</label>
              <select id="r-kind" class="field" (change)="kind.set(value($event))">
                <option value="">{{ i18n.t('everyKind') }}</option>
                @for (k of kinds; track k) { <option [value]="k" [selected]="k === kind()">{{ k }}</option> }
              </select>
              <label for="r-suffix">{{ i18n.t('ruleSuffix') }}</label>
              <input id="r-suffix" class="field" [value]="suffix()" (input)="suffix.set(value($event))">
              <label for="r-super">{{ i18n.t('ruleSupertype') }}</label>
              <input id="r-super" class="field" [value]="supertype()" (input)="supertype.set(value($event))">
              <label for="r-role">{{ i18n.t('role') }}</label>
              <select id="r-role" class="field" (change)="role.set(value($event))">
                <option value="">{{ i18n.t('choose') }}</option>
                @for (r of roles; track r) { <option [value]="r" [selected]="r === role()">{{ r }}</option> }
                <option value="IGNORE" [selected]="role() === 'IGNORE'">IGNORE ({{ i18n.t('wayExclude') }})</option>
              </select>
              <label for="r-priority">{{ i18n.t('rulePriority') }}</label>
              <input id="r-priority" class="field" type="number" [value]="priority()" (input)="priority.set(number($event))">
              <span></span>
              <label class="check"><input type="checkbox" [checked]="query()" (change)="query.set(!query())"> {{ i18n.t('ruleQuery') }}</label>
            </div>
          }
        } @else {
          @if (target.kind === 'REMOVE_PART') {
            <p>{{ i18n.t('removePartNote') }} <b>{{ target.part }}</b></p>
          } @else {
            <div class="form">
              <label for="p-name">{{ i18n.t('partName') }}</label>
              <input id="p-name" class="field" [value]="name()" (input)="name.set(value($event))">
              <label for="p-packages">{{ i18n.t('partPackages') }}</label>
              <input id="p-packages" class="field" [value]="packages()" (input)="packages.set(value($event))" placeholder="domain.order.., application.order..">
              @if (target.modules?.length) {
                <span class="sub">{{ i18n.t('partModules') }}</span>
                <code>{{ target.modules?.join(', ') }}</code>
              }
              @if (target.kind === 'ADD_PART') {
                <span></span>
                <label class="check"><input type="checkbox" [checked]="common()" (change)="common.set(!common())"> {{ i18n.t('partCommon') }}</label>
              }
              <label for="p-description">{{ i18n.t('partDescription') }}</label>
              <input id="p-description" class="field" [value]="description()" (input)="description.set(value($event))">
            </div>
          }
        }

        <section class="change" aria-live="polite">
          <h3>{{ i18n.t('preview') }}</h3>
          @if (conflict(); as problem) {
            <p class="note error" role="alert">{{ i18n.t('conflict').replace('{time}', '') }}</p>
            <button class="btn small" type="button" (click)="reload()">{{ i18n.t('reload') }}</button>
          } @else if (problem(); as p) {
            <p class="note error" role="alert">{{ p.detail }}</p>
          } @else if (result(); as r) {
            @if (r.rejection) {
              <p class="note error" role="alert">{{ rejection(r) }}</p>
            } @else {
              <p class="impact"><b>{{ i18n.t('impactHits').replace('{n}', '' + r.hits.length) }}</b>
                · {{ i18n.t('impactChanged').replace('{n}', '' + r.changed.length) }}
                · {{ i18n.t('impactNotApplied').replace('{n}', '' + r.notApplied.length) }}</p>
              @if (r.changed.length > 0) {
                <h4>{{ i18n.t('impactChangedList') }}</h4>
                <ul class="types">
                  @for (c of r.changed.slice(0, shown); track c.type.id) {
                    <li><span class="mono">{{ c.type.label }}</span>
                      @if (c.before.join() !== c.after.join()) { {{ c.before.join(', ') || '–' }} → <b>{{ c.after.join(', ') || '–' }}</b> }
                      @if (c.partBefore !== c.partAfter) { · {{ i18n.t('part') }} {{ c.partBefore ?? '–' }} → <b>{{ c.partAfter ?? '–' }}</b> }</li>
                  }
                </ul>
                @if (r.changed.length > shown) { <p class="sub">{{ i18n.t('andMore').replace('{n}', '' + (r.changed.length - shown)) }}</p> }
              }
              @if (r.notApplied.length > 0) {
                <h4>{{ i18n.t('impactNotAppliedList') }}</h4>
                <ul class="types">
                  @for (n of r.notApplied.slice(0, shown); track n.type.id) {
                    <li><span class="mono">{{ n.type.label }}</span> · {{ reason(n.reason) }} <code>{{ n.by }}</code></li>
                  }
                </ul>
                @if (r.notApplied.length > shown) { <p class="sub">{{ i18n.t('andMore').replace('{n}', '' + (r.notApplied.length - shown)) }}</p> }
              }
              <h4>{{ i18n.t('fileChange') }}</h4>
              <dl-excerpt [lines]="r.excerpt" />
              <p class="sub">{{ i18n.t('restUnchanged') }}</p>
            }
          } @else if (request()) {
            <p class="sub">{{ i18n.t('loading') }}</p>
          } @else {
            <p class="sub">{{ i18n.t('fillRule') }}</p>
          }
        </section>
        <footer class="panel-foot">
          <button class="btn primary" type="button" [disabled]="!canSave()" (click)="save(target)">{{ i18n.t('save') }}</button>
          <button class="btn" type="button" (click)="edit.close()">{{ i18n.t('cancel') }}</button>
        </footer>
      </aside>
    }`,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, .25); z-index: 20; }
    .panel { position: fixed; top: 0; right: 0; bottom: 0; width: min(600px, 100vw); background: var(--surface);
      border-left: 1px solid var(--line); z-index: 21; overflow-y: auto; padding: 16px 18px; display: flex;
      flex-direction: column; gap: 12px; }
    .panel-head { display: flex; justify-content: space-between; gap: 8px; align-items: flex-start; }
    .panel-head h2 { font-size: 16px; margin: 0; }
    .form { display: grid; grid-template-columns: max-content 1fr; gap: 6px 10px; align-items: center; }
    .check { display: flex; gap: 6px; align-items: center; }
    .change h3, .change h4 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted);
      margin: 8px 0 4px; }
    .types { margin: 0; padding-left: 18px; font-size: 13px; }
    .impact { margin: 4px 0; }
    .panel-foot { display: flex; gap: 8px; margin-top: auto; padding-top: 8px; border-top: 1px solid var(--line); }`,
})
export class RulePanel {
  protected readonly i18n = inject(I18n);
  protected readonly edit = inject(RuleEdit);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);
  protected readonly roles = ROLES;
  protected readonly kinds = KINDS;
  protected readonly shown = SHOWN;

  protected readonly id = signal('');
  protected readonly pattern = signal('');
  protected readonly kind = signal('');
  protected readonly suffix = signal('');
  protected readonly supertype = signal('');
  protected readonly role = signal('');
  protected readonly priority = signal(0);
  protected readonly query = signal(false);
  protected readonly name = signal('');
  protected readonly packages = signal('');
  protected readonly description = signal('');
  protected readonly common = signal(false);
  protected readonly result = signal<RuleChangeResult | undefined>(undefined);
  protected readonly problem = signal<Problem | undefined>(undefined);
  protected readonly conflict = signal<Problem | undefined>(undefined);
  protected readonly busy = signal(false);
  private readonly fingerprint = signal<string | undefined>(undefined);
  private readonly reloads = signal(0);
  private call = 0;
  private timer?: ReturnType<typeof setTimeout>;

  /** The change the inputs describe; undefined while a required input is missing. */
  protected readonly request = computed<RuleRequest | undefined>(() => {
    const target = this.edit.target();
    this.reloads();
    if (!target) {
      return undefined;
    }
    const base = { kind: target.kind, index: target.index ?? 0, part: target.part ?? null,
      adopted: !!target.adopted };
    switch (target.kind) {
      case 'REMOVE_RULE':
      case 'REMOVE_PART':
        return base;
      case 'ADD_PART':
      case 'CHANGE_PART':
        return { ...base, newPart: { name: this.name(), packages: this.packages().split(',').map((p) => p.trim())
          .filter((p) => p), description: this.description() || null, modules: target.modules ?? [],
          common: target.kind === 'ADD_PART' && this.common() } };
      default:
        return { ...base, rule: { id: this.id() || null, pattern: this.pattern() || null, kind: this.kind() || null,
          nameSuffix: this.suffix() || null, supertype: this.supertype() || null,
          roles: this.role() && this.role() !== 'IGNORE' ? [this.role()] : [], priority: this.priority(),
          query: this.query(), ignore: this.role() === 'IGNORE' } };
    }
  });

  protected readonly canSave = computed(() => {
    const result = this.result();
    return !this.busy() && !this.conflict() && !!result && !result.rejection && result.excerpt.length > 0;
  });

  constructor() {
    effect(() => {
      const target = this.edit.target();
      untracked(() => this.fill(target));
    });
    effect(() => {
      const request = this.request();
      const target = this.edit.target();
      untracked(() => this.schedule(target, request));
    });
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.edit.target()) {
      this.edit.close();
    }
  }

  protected isRule(target: RuleTarget): boolean {
    return target.kind.endsWith('_RULE');
  }

  protected title(target: RuleTarget): string {
    const keys: Record<RuleTarget['kind'], TextKey> = { ADD_RULE: 'newRule', CHANGE_RULE: 'changeRule',
      REMOVE_RULE: 'removeRule', ADD_PART: 'newPart', CHANGE_PART: 'changePart', REMOVE_PART: 'removePart' };
    return this.i18n.t(keys[target.kind]) + (target.part ? ': ' + target.part : '');
  }

  protected ruleText(): string {
    const rule = this.edit.target()?.rule;
    return rule ? `${rule.id ?? ''} ${rule.pattern ?? ''} → ${(rule.roles ?? []).join(', ') || 'IGNORE'}` : '';
  }

  protected value(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  protected number(event: Event): number {
    const value = Number((event.target as HTMLInputElement).value);
    return Number.isFinite(value) ? Math.trunc(value) : 0;
  }

  protected rejection(result: RuleChangeResult): string {
    const key = result.rejection ? REJECTIONS[result.rejection] : undefined;
    return key ? this.i18n.t(key) : String(result.rejection);
  }

  protected reason(reason: string): string {
    return REASONS[reason] ? this.i18n.t(REASONS[reason]) : reason;
  }

  protected reload(): void {
    this.conflict.set(undefined);
    this.fingerprint.set(undefined);
    this.reloads.update((count) => count + 1);
  }

  protected save(target: RuleTarget): void {
    const request = this.request();
    const fingerprint = this.fingerprint();
    if (!request || !fingerprint) {
      return;
    }
    this.busy.set(true);
    this.runs.expect(target.app);
    this.api.changeRules(target.app, { ...request, fingerprint }).then((result) => {
      this.busy.set(false);
      this.runs.saved(target.app, result.file);
      this.edit.close();
    }, (error: unknown) => {
      this.busy.set(false);
      this.runs.forget(target.app);
      const problem = problemOf(error);
      if (problem.status === 409) {
        this.conflict.set(problem);
      } else {
        this.problem.set(problem);
      }
    });
  }

  private fill(target: RuleTarget | undefined): void {
    const rule = target?.rule;
    this.id.set(rule?.id ?? '');
    this.pattern.set(rule?.pattern ?? '');
    this.kind.set(rule?.kind ?? '');
    this.suffix.set(rule?.nameSuffix ?? '');
    this.supertype.set(rule?.supertype ?? '');
    this.role.set(rule?.ignore ? 'IGNORE' : rule?.roles?.[0] ?? '');
    this.priority.set(rule?.priority ?? 0);
    this.query.set(!!rule?.query);
    this.name.set(target?.kind === 'ADD_PART' ? target.name ?? '' : target?.part ?? '');
    this.common.set(!!target?.common);
    this.packages.set((target?.packages ?? []).join(', '));
    this.description.set(target?.description ?? '');
    this.result.set(undefined);
    this.problem.set(undefined);
    this.conflict.set(undefined);
    this.fingerprint.set(undefined);
  }

  /** Previews after a short pause in typing, so that not every key starts a build of the model. */
  private schedule(target: RuleTarget | undefined, request: RuleRequest | undefined): void {
    clearTimeout(this.timer);
    const call = ++this.call;
    this.result.set(undefined);
    this.problem.set(undefined);
    if (!target || !request) {
      return;
    }
    this.timer = setTimeout(() => this.api.previewRules(target.app, request).then((result) => {
      if (call === this.call) {
        this.result.set(result);
        this.fingerprint.set(result.fingerprint);
      }
    }, (error: unknown) => {
      if (call === this.call) {
        this.problem.set(problemOf(error));
      }
    }), 400);
  }
}
