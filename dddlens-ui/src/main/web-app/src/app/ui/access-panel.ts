import { A11yModule } from '@angular/cdk/a11y';
import { Component, HostListener, computed, effect, inject, signal, untracked } from '@angular/core';
import { AccessFix, AccessTarget } from '../core/access-fix';
import { ApiService, problemOf } from '../core/api/api.service';
import type { AccessMethod, AccessOptions, AccessRequest, CorrectionResult, Problem } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { Runs } from '../core/runs';

/** What the user may choose for the access of a table; remove takes the setting away. */
type Choice = 'read' | 'write' | 'none' | 'remove';

/** Texts for the reasons of a rejection. */
const REJECTIONS: Record<string, TextKey> = {
  INVALID_ACCESS: 'rejectInvalidAccess',
  ACCESS_NOT_REACHED: 'rejectAccessNotReached',
  NO_ENTRY: 'rejectNoSetting',
};

/**
 * The panel "Zugriff festlegen": sets in the configuration whether a port method reads, writes or does not use a table
 * of a use case, always with a preview of the change of the file. Saving starts a quick run like any correction.
 */
@Component({
  selector: 'dl-access-panel',
  imports: [A11yModule],
  template: `
    @if (access.target(); as target) {
      <div class="backdrop" (click)="access.close()" aria-hidden="true"></div>
      <aside class="panel" role="dialog" aria-modal="true" aria-labelledby="access-title" cdkTrapFocus
        [cdkTrapFocusAutoCapture]="true">
        <header class="panel-head">
          <h2 id="access-title">{{ i18n.t('accessTitle') }}: <span class="mono">{{ target.table }}</span></h2>
          <button class="btn small" type="button" (click)="access.close()">{{ i18n.t('close') }}</button>
        </header>
        <p class="sub">{{ i18n.t('accessIntro') }}</p>
        @if (loadProblem(); as problem) {
          <p class="note error" role="alert">{{ problem.detail }}</p>
        } @else if (options(); as o) {
          @if (o.methods.length === 0) {
            <p class="note info">{{ i18n.t('accessNoMethods') }}</p>
          } @else {
            <fieldset class="ways">
              <legend>{{ i18n.t('accessMethod') }}</legend>
              @for (m of o.methods; track m.method) {
                <label class="way"><input type="radio" name="access-method" [value]="m.method" [checked]="method() === m.method" (change)="pick(m)">
                  <span><b class="mono">{{ m.port.label }}.{{ m.name }}</b>
                    <small class="sub">{{ i18n.t('accessDerived') }}: {{ accessText(m.derived.toLowerCase()) }}
                      @if (m.configured) { · {{ i18n.t('accessSet') }}: {{ accessText(m.configured) }} }
                      · {{ adapters(m) }}</small></span>
                </label>
              }
            </fieldset>
            @if (selected(); as m) {
              <fieldset class="ways">
                <legend>{{ i18n.t('accessChoice') }}</legend>
                @for (value of values; track value) {
                  <label class="way"><input type="radio" name="access-choice" [value]="value" [checked]="choice() === value" (change)="choice.set(value)">
                    <span><b>{{ accessText(value) }}</b>
                      @if (value === 'none') { <small class="sub">{{ i18n.t('accessNoneNote') }}</small> }</span></label>
                }
                @if (m.configured) {
                  <label class="way"><input type="radio" name="access-choice" value="remove" [checked]="choice() === 'remove'" (change)="choice.set('remove')">
                    <span><b>{{ i18n.t('accessRemove') }}</b> <small class="sub">{{ i18n.t('accessRemoveNote') }}</small></span></label>
                }
              </fieldset>
              <p class="sub">{{ scopeText(m, target) }}</p>
            }
          }

          <section class="change" aria-live="polite">
            <h3>{{ i18n.t('fileChange') }}</h3>
            <p class="sub mono">{{ o.file }}</p>
            @if (conflict(); as problem) {
              <p class="note error" role="alert">{{ problem.detail }}</p>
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
            <button class="btn" type="button" (click)="access.close()">{{ i18n.t('cancel') }}</button>
          </footer>
        } @else {
          <p class="sub">{{ i18n.t('readingTypes') }}</p>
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
    .way { display: flex; gap: 8px; align-items: flex-start; min-height: 28px; cursor: pointer; overflow-wrap: anywhere; }
    .way small { display: block; }
    .change h3 { font-size: 12px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; }
    .diff { background: var(--code); border-radius: var(--radius-box); padding: 8px 0; overflow-x: auto;
      font-family: var(--mono); font-size: 12px; margin: 6px 0; }
    .line { display: block; padding: 0 10px; white-space: pre; }
    .line.added { background: var(--new-soft); color: var(--new); }
    .line.removed { background: var(--del-soft); color: var(--del); }
    .no { display: inline-block; min-width: 3ch; color: var(--muted); margin-right: 8px; text-align: right; }
    .panel-foot { display: flex; gap: 8px; margin-top: auto; padding-top: 8px; border-top: 1px solid var(--line); }`,
})
export class AccessPanel {
  protected readonly i18n = inject(I18n);
  protected readonly access = inject(AccessFix);
  private readonly api = inject(ApiService);
  private readonly runs = inject(Runs);

  protected readonly values: Choice[] = ['read', 'write', 'none'];
  protected readonly options = signal<AccessOptions | undefined>(undefined);
  protected readonly loadProblem = signal<Problem | undefined>(undefined);
  protected readonly method = signal<string | undefined>(undefined);
  protected readonly choice = signal<Choice | undefined>(undefined);
  protected readonly preview = signal<CorrectionResult | undefined>(undefined);
  protected readonly conflict = signal<Problem | undefined>(undefined);
  protected readonly saveProblem = signal<Problem | undefined>(undefined);
  protected readonly busy = signal(false);
  private readonly reloads = signal(0);
  private shown?: AccessTarget;
  private previewCall = 0;

  protected readonly selected = computed<AccessMethod | undefined>(() =>
    this.options()?.methods.find((m) => m.method === this.method()));

  /** The setting the inputs describe; undefined while incomplete. */
  protected readonly request = computed<AccessRequest | undefined>(() => {
    const target = this.access.target();
    const options = this.options();
    const method = this.selected();
    const choice = this.choice();
    if (!target || !options || !method || !choice) {
      return undefined;
    }
    return { useCase: target.useCase, method: method.method, table: target.table,
      access: choice === 'remove' ? null : choice, fingerprint: options.fingerprint };
  });

  protected readonly canSave = computed(() => {
    const preview = this.preview();
    return !this.busy() && !this.conflict() && !!this.request() && !!preview && !preview.rejection
      && preview.excerpt.length > 0;
  });

  constructor() {
    effect(() => {
      const target = this.access.target();
      this.reloads();
      untracked(() => this.open(target));
    });
    effect(() => {
      const request = this.request();
      const target = this.access.target();
      untracked(() => this.previewOf(target, request));
    });
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.access.target()) {
      this.access.close();
    }
  }

  protected pick(method: AccessMethod): void {
    this.method.set(method.method);
    this.choice.set(undefined);
  }

  protected reload(): void {
    this.conflict.set(undefined);
    this.reloads.update((count) => count + 1);
  }

  protected accessText(value: string): string {
    switch (value) {
      case 'read':
        return this.i18n.t('accessRead');
      case 'write':
        return this.i18n.t('accessWrite');
      case 'none':
        return this.i18n.t('accessNone');
      default:
        return value;
    }
  }

  protected adapters(method: AccessMethod): string {
    return method.adapters.map((adapter) => adapter.label).join(', ');
  }

  protected scopeText(method: AccessMethod, target: AccessTarget): string {
    if (method.scope === 'TABLE') {
      return this.i18n.t('accessExisting');
    }
    if (method.target === 'METHOD') {
      return this.i18n.t('accessForMethod');
    }
    const others = method.tables.filter((table) => table !== target.table).join(', ');
    return this.i18n.t('accessForTable').replace('{tables}', others);
  }

  protected save(target: AccessTarget, options: AccessOptions): void {
    const request = this.request();
    if (!request) {
      return;
    }
    this.busy.set(true);
    this.saveProblem.set(undefined);
    this.runs.expect(target.app);
    this.api.setAccess(target.app, request).then((result) => {
      this.busy.set(false);
      this.runs.saved(target.app, result.file || options.file);
      this.access.close();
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

  protected rejection(result: CorrectionResult): string {
    const key = result.rejection ? REJECTIONS[result.rejection] : undefined;
    return key ? this.i18n.t(key) : String(result.rejection);
  }

  protected mark(kind: string): string {
    return kind === 'ADDED' ? '+' : kind === 'REMOVED' ? '−' : ' ';
  }

  private open(target: AccessTarget | undefined): void {
    // loading the same table again (after a conflict) keeps what the user chose
    const same = !!target && !!this.shown && this.shown.app === target.app && this.shown.useCase === target.useCase
      && this.shown.table === target.table;
    this.shown = target;
    this.options.set(undefined);
    this.loadProblem.set(undefined);
    this.preview.set(undefined);
    this.saveProblem.set(undefined);
    if (!same) {
      this.method.set(undefined);
      this.choice.set(undefined);
      this.conflict.set(undefined);
    }
    if (!target) {
      return;
    }
    this.api.accessOptions(target.app, target.useCase, target.table).then((options) => {
      this.options.set(options);
      if (!same && options.methods.length === 1) {
        this.method.set(options.methods[0].method);
      }
    }, (error: unknown) => this.loadProblem.set(problemOf(error)));
  }

  private previewOf(target: AccessTarget | undefined, request: AccessRequest | undefined): void {
    const call = ++this.previewCall;
    this.preview.set(undefined);
    this.saveProblem.set(undefined);
    if (!target || !request) {
      return;
    }
    this.api.previewAccess(target.app, request).then((result) => {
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
