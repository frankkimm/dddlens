import { A11yModule } from '@angular/cdk/a11y';
import { Component, HostListener, computed, effect, inject, signal, untracked } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { CorrectionKind, CorrectionRequest, CorrectionResult, FixOptions, Problem } from '../core/api/types';
import { Fix, FixTarget } from '../core/fix';
import { I18n, TextKey } from '../core/i18n';
import { Runs } from '../core/runs';

/** The ways to correct a type. */
type Way = 'adopt' | 'role' | 'part' | 'exclude' | 'remove';

/** Roles that need an identity field, and the one that needs an aggregate. */
const WITH_IDENTITY = ['AGGREGATE_ROOT', 'ENTITY'];
const REPOSITORY = 'REPOSITORY';

/** Texts for the reasons of a rejection. */
const REJECTIONS: Record<string, TextKey> = {
  CODE_ROLE: 'rejectCodeRole',
  BY_CONVENTION: 'rejectByConvention',
  NO_ROLE: 'rejectNoRole',
  CONFLICTING_ROLES: 'rejectConflictingRoles',
  MISSING_IDENTITY: 'rejectMissingIdentity',
  UNKNOWN_AGGREGATE: 'rejectUnknownAggregate',
  UNKNOWN_DETAIL: 'rejectUnknownDetail',
  UNKNOWN_PART: 'rejectUnknownPart',
  NO_ENTRY: 'rejectNoEntry',
  UNKNOWN_TYPE: 'rejectUnknownType',
  UNKNOWN_ROLE: 'rejectUnknownRole',
};

/**
 * The panel "Beheben": corrects the assignment of one type in the configuration of its application, always with a
 * preview of the change of the file. Saving starts a quick run; the status line tells when it is taken over.
 */
@Component({
  selector: 'dl-fix-panel',
  imports: [A11yModule],
  template: `
    @if (fix.target(); as target) {
      <div class="backdrop" (click)="fix.close()" aria-hidden="true"></div>
      <aside class="panel" role="dialog" aria-modal="true" aria-labelledby="fix-title" cdkTrapFocus
        [cdkTrapFocusAutoCapture]="true">
        <header class="panel-head">
          <h2 id="fix-title">{{ i18n.t('fixTitle') }}: <span class="mono">{{ target.label }}</span></h2>
          <button class="btn small" type="button" (click)="fix.close()">{{ i18n.t('close') }}</button>
        </header>
        @if (loadProblem(); as problem) {
          <p class="note error" role="alert">{{ problem.detail }}</p>
        } @else if (options(); as o) {
          @if (o.codeRoles.length > 0) {
            <p class="note info">
              {{ i18n.t('codeRoleIs') }} <b>{{ codeRoleText(o) }}</b>. {{ i18n.t('codeFirst') }}
            </p>
          }
          <fieldset class="ways">
            <legend>{{ i18n.t('fixWay') }}</legend>
            @if (o.proposal; as p) {
              <label class="way"><input type="radio" name="way" value="adopt" [checked]="way() === 'adopt'" (change)="way.set('adopt')">
                <span><b>{{ i18n.t('wayAdopt') }}</b>: {{ p.roles.join(', ') }}
                  @if (p.confidence) { <span class="tag">{{ p.confidence }}</span> }
                  <small class="sub">{{ p.evidence.join(' · ') }}</small></span>
              </label>
            }
            <label class="way"><input type="radio" name="way" value="role" [checked]="way() === 'role'" (change)="way.set('role')">
              <span><b>{{ i18n.t('wayRole') }}</b></span></label>
            @if (way() === 'role') {
              <div class="inputs">
                <label for="fix-role" class="sub">{{ i18n.t('role') }}</label>
                <select id="fix-role" class="field" [value]="role()" (change)="role.set($any($event.target).value)">
                  <option value="">{{ i18n.t('choose') }}</option>
                  @for (choice of o.choices; track choice) { <option [value]="choice" [selected]="choice === role()">{{ choice }}</option> }
                </select>
                @if (needsIdentity()) {
                  <label for="fix-identity" class="sub">{{ i18n.t('identityField') }}</label>
                  <select id="fix-identity" class="field" (change)="identity.set($any($event.target).value)">
                    <option value="">{{ i18n.t('identityAuto') }}</option>
                    @for (field of o.fields; track field.name) { <option [value]="field.name" [selected]="field.name === identity()">{{ field.name }} ({{ simple(field.type) }})</option> }
                  </select>
                }
                @if (needsAggregate()) {
                  <label for="fix-aggregate" class="sub">{{ i18n.t('aggregate') }}</label>
                  <select id="fix-aggregate" class="field" (change)="aggregate.set($any($event.target).value)">
                    <option value="">{{ i18n.t('choose') }}</option>
                    @for (root of o.aggregates; track root.id) { <option [value]="root.id" [selected]="root.id === aggregate()">{{ root.label }}</option> }
                  </select>
                }
              </div>
            }
            @if (o.parts.length > 0) {
              <label class="way"><input type="radio" name="way" value="part" [checked]="way() === 'part'" (change)="way.set('part')">
                <span><b>{{ i18n.t('wayPart') }}</b></span></label>
              @if (way() === 'part') {
                <div class="inputs">
                  <label for="fix-part" class="sub">{{ i18n.t('part') }}</label>
                  <select id="fix-part" class="field" (change)="part.set($any($event.target).value)">
                    <option value="">{{ i18n.t('choose') }}</option>
                    @for (name of o.parts; track name) { <option [value]="name" [selected]="name === part()">{{ name }}</option> }
                  </select>
                </div>
              }
            }
            @if (o.codeRoles.length === 0) {
              <label class="way"><input type="radio" name="way" value="exclude" [checked]="way() === 'exclude'" (change)="way.set('exclude')">
                <span><b>{{ i18n.t('wayExclude') }}</b> <small class="sub">{{ i18n.t('wayExcludeNote') }}</small></span></label>
            }
            @if (o.entry) {
              <label class="way"><input type="radio" name="way" value="remove" [checked]="way() === 'remove'" (change)="way.set('remove')">
                <span><b>{{ i18n.t('wayRemove') }}</b> <small class="sub">{{ i18n.t('wayRemoveNote') }}</small></span></label>
            }
          </fieldset>

          <section class="change" aria-live="polite">
            <h3>{{ i18n.t('fileChange') }}</h3>
            <p class="sub mono">{{ o.file }}</p>
            @if (conflict(); as problem) {
              <p class="note error" role="alert">{{ conflictText(problem) }}</p>
              <button class="btn small" type="button" (click)="reload()">{{ i18n.t('reload') }}</button>
            } @else if (saveProblem(); as problem) {
              <p class="note error" role="alert">{{ problem.detail }}</p>
            } @else if (preview(); as p) {
              @if (p.rejection) {
                <p class="note error" role="alert">{{ rejection(p) }}</p>
              } @else if (p.excerpt.length > 0) {
                <pre class="diff" role="region" tabindex="0" [attr.aria-label]="i18n.t('fileChange')">@for (line of p.excerpt; track $index) {<span [class]="'line ' + line.kind.toLowerCase()"><span class="no">{{ line.kind === 'GAP' ? '' : line.number }}</span>{{ mark(line.kind) }} {{ line.text }}</span>
}</pre>
                <p class="sub">{{ i18n.t('restUnchanged') }}</p>
              } @else {
                <p class="sub">{{ i18n.t('nothingChanges') }}</p>
              }
            } @else if (request()) {
              <p class="sub">{{ i18n.t('loading') }}</p>
            } @else {
              <p class="sub">{{ i18n.t('chooseWay') }}</p>
            }
          </section>
          <footer class="panel-foot">
            <button class="btn primary" type="button" [disabled]="!canSave()" (click)="save(target, o)">{{ i18n.t('save') }}</button>
            <button class="btn" type="button" (click)="fix.close()">{{ i18n.t('cancel') }}</button>
          </footer>
        } @else {
          <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
        }
      </aside>
    }`,
  styles: `
    .backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, .25); z-index: 20; }
    .panel { position: fixed; top: 0; right: 0; bottom: 0; width: min(560px, 100vw); background: var(--surface);
      border-left: 1px solid var(--line); z-index: 21; overflow-y: auto; padding: 16px 18px; display: flex;
      flex-direction: column; gap: 12px; }
    .panel-head { display: flex; justify-content: space-between; gap: 8px; align-items: flex-start; }
    .panel-head h2 { font-size: 16px; margin: 0; overflow-wrap: anywhere; }
    .ways { border: 1px solid var(--line); border-radius: var(--radius-box); padding: 8px 12px; margin: 0;
      display: flex; flex-direction: column; gap: 6px; }
    .ways legend { font-weight: 600; padding: 0 4px; }
    .way { display: flex; gap: 8px; align-items: flex-start; min-height: 28px; cursor: pointer; }
    .way small { display: block; }
    .inputs { display: grid; grid-template-columns: max-content 1fr; gap: 6px 10px; align-items: center;
      margin: 0 0 6px 26px; }
    .change h3 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; }
    .diff { background: var(--code); border-radius: var(--radius-box); padding: 8px 0; overflow-x: auto;
      font-family: var(--mono); font-size: 12px; margin: 6px 0; }
    .line { display: block; padding: 0 10px; white-space: pre; }
    .line.added { background: var(--new-soft); color: var(--new); }
    .line.removed { background: var(--del-soft); color: var(--del); }
    .no { display: inline-block; min-width: 3ch; color: var(--muted); margin-right: 8px; text-align: right; }
    .panel-foot { display: flex; gap: 8px; margin-top: auto; padding-top: 8px; border-top: 1px solid var(--line); }`,
})
export class FixPanel {
  protected readonly i18n = inject(I18n);
  protected readonly fix = inject(Fix);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);

  protected readonly options = signal<FixOptions | undefined>(undefined);
  protected readonly loadProblem = signal<Problem | undefined>(undefined);
  protected readonly way = signal<Way | undefined>(undefined);
  protected readonly role = signal('');
  protected readonly identity = signal('');
  protected readonly aggregate = signal('');
  protected readonly part = signal('');
  protected readonly preview = signal<CorrectionResult | undefined>(undefined);
  protected readonly conflict = signal<Problem | undefined>(undefined);
  protected readonly saveProblem = signal<Problem | undefined>(undefined);
  protected readonly busy = signal(false);
  private readonly reloads = signal(0);
  private shown?: FixTarget;
  private previewCall = 0;

  protected readonly needsIdentity = computed(() => WITH_IDENTITY.includes(this.role()));
  protected readonly needsAggregate = computed(() => this.role() === REPOSITORY);

  /** The correction the inputs describe; undefined while incomplete. */
  protected readonly request = computed<CorrectionRequest | undefined>(() => {
    const target = this.fix.target();
    const options = this.options();
    const way = this.way();
    if (!target || !options || !way) {
      return undefined;
    }
    const base = { type: target.type, fingerprint: options.fingerprint };
    switch (way) {
      case 'adopt':
        return options.proposal ? { ...base, kind: 'ASSIGN_ROLE' as CorrectionKind, roles: options.proposal.roles,
          details: options.proposal.details, adopted: true } : undefined;
      case 'role': {
        if (!this.role()) {
          return undefined;
        }
        const details: Record<string, string> = {};
        if (this.needsIdentity() && this.identity()) {
          details['identity'] = this.identity();
        }
        if (this.needsAggregate() && this.aggregate()) {
          details['aggregate'] = this.aggregate();
        }
        return { ...base, kind: 'ASSIGN_ROLE', roles: [this.role()], details };
      }
      case 'part':
        return this.part() ? { ...base, kind: 'ASSIGN_PART', part: this.part() } : undefined;
      case 'exclude':
        return { ...base, kind: 'EXCLUDE' };
      case 'remove':
        return { ...base, kind: 'REMOVE_ENTRY' };
    }
  });

  protected readonly canSave = computed(() => {
    const preview = this.preview();
    return !this.busy() && !this.conflict() && !!this.request() && !!preview && !preview.rejection
      && preview.excerpt.length > 0;
  });

  constructor() {
    effect(() => {
      const target = this.fix.target();
      this.reloads();
      untracked(() => this.open(target));
    });
    effect(() => {
      const request = this.request();
      const target = this.fix.target();
      untracked(() => this.previewOf(target, request));
    });
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.fix.target()) {
      this.fix.close();
    }
  }

  protected reload(): void {
    this.conflict.set(undefined);
    this.reloads.update((count) => count + 1);
  }

  protected save(target: FixTarget, options: FixOptions): void {
    const request = this.request();
    if (!request) {
      return;
    }
    this.busy.set(true);
    this.saveProblem.set(undefined);
    this.runs.expect(target.app);
    this.api.correct(target.app, request).then((result) => {
      this.busy.set(false);
      this.runs.saved(target.app, result.file || options.file);
      this.fix.close();
    }, (error: unknown) => {
      this.busy.set(false);
      this.runs.forget(target.app);
      const problem = problemOf(error);
      if (problem.status === 409) {
        this.conflict.set(problem);
      } else if (problem.status === 400 && problem.code && REJECTIONS[problem.code]) {
        this.preview.set({ file: options.file, fingerprint: options.fingerprint, rejection: problem.code,
          field: problem.field ?? null, excerpt: [], saved: false });
      } else {
        this.saveProblem.set(problem);
      }
    });
  }

  protected conflictText(problem: Problem): string {
    // the server names the time of the change at the end of its message
    const at = /at (\d{4}-\d{2}-\d{2}T[\d:.]+Z)/.exec(problem.detail);
    const time = at ? new Date(at[1]).toLocaleTimeString(this.i18n.language(), { hour: '2-digit', minute: '2-digit' }) : '';
    return this.i18n.t('conflict').replace('{time}', time ? (this.i18n.language() === 'de' ? ' (um ' : ' (at ') + time + ')' : '');
  }

  protected rejection(result: CorrectionResult): string {
    const key = result.rejection ? REJECTIONS[result.rejection] : undefined;
    return key ? this.i18n.t(key) : String(result.rejection);
  }

  protected codeRoleText(options: FixOptions): string {
    return options.codeRoles.map((role) => `${role.role} (${role.sourceRef ?? role.sourceKind})`).join(', ');
  }

  protected mark(kind: string): string {
    return kind === 'ADDED' ? '+' : kind === 'REMOVED' ? '−' : ' ';
  }

  protected simple(type: string): string {
    return type.substring(type.lastIndexOf('.') + 1);
  }

  private open(target: FixTarget | undefined): void {
    // loading the same type again (after a conflict) keeps what the user chose
    const same = !!target && !!this.shown && this.shown.app === target.app && this.shown.type === target.type;
    this.shown = target;
    this.options.set(undefined);
    this.loadProblem.set(undefined);
    this.preview.set(undefined);
    this.saveProblem.set(undefined);
    if (!same) {
      this.way.set(undefined);
      this.role.set('');
      this.identity.set('');
      this.aggregate.set('');
      this.part.set('');
      this.conflict.set(undefined);
    }
    if (!target) {
      return;
    }
    this.api.fixOptions(target.app, target.type).then((options) => {
      this.options.set(options);
      if (!same) {
        this.way.set(target.remove ? 'remove' : target.adopt && options.proposal ? 'adopt' : undefined);
      }
    }, (error: unknown) => this.loadProblem.set(problemOf(error)));
  }

  private previewOf(target: FixTarget | undefined, request: CorrectionRequest | undefined): void {
    const call = ++this.previewCall;
    this.preview.set(undefined);
    this.saveProblem.set(undefined);
    if (!target || !request) {
      return;
    }
    this.api.previewCorrection(target.app, request).then((result) => {
      if (call === this.previewCall) {
        this.preview.set(result);
      }
    }, (error: unknown) => {
      if (call === this.previewCall) {
        this.saveProblem.set(problemOf(error));
      }
    });
  }
}
