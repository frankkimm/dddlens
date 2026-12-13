import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { Source, SourceLink } from '../core/api/types';
import { I18n } from '../core/i18n';
import { Preferences } from '../core/preferences';

/** How many lines an excerpt shows before and after its line. */
const BEFORE = 3;
const AFTER = 14;

/**
 * The source of a type of a backend, of a component or service of a frontend or a file of a copy of the deliveries,
 * read-only, with "open in IDE".
 * The whole file marks the line of the declaration; an excerpt shows the lines around a given line, e.g. a call.
 */
@Component({
  selector: 'dl-source-code',
  imports: [RouterLink],
  template: `
    <div class="code-head">
      @if (heading()) { <h2 class="h3">{{ i18n.t('code') }}</h2> } @else { <span></span> }
      <span class="actions">
        @if (!auto()) {
          @if (source()) {
            <button class="btn small" type="button" (click)="hide()">{{ i18n.t('hideCode') }}</button>
          } @else {
            <button class="btn small" type="button" [disabled]="loading()" (click)="show()">{{ i18n.t('showCode') }}</button>
          }
        }
        <button class="btn small" type="button" [disabled]="opening()" (click)="openInIde()">{{ i18n.t('openInIde') }}</button>
      </span>
    </div>
    @if (ideNote(); as note) {
      <p class="note" [class.ok]="note.ok" [class.warn]="!note.ok" role="status">{{ note.text }}
        @if (!note.ok) { <a routerLink="/settings" fragment="machine">{{ i18n.t('machineSettings') }}</a> }</p>
    }
    @if (source(); as s) {
      <pre class="code" tabindex="0" [attr.aria-label]="i18n.t('code')"><code>@for (line of lines(); track line.number) {<span class="line" [class.mark]="line.number === focus()"><span class="number" aria-hidden="true">{{ line.number }}</span>{{ line.text }}</span>}</code></pre>
      <p class="sub">{{ i18n.t('readOnly') }} · {{ s.path }}@if (excerpt()) { · {{ first() }}–{{ last() }} }
        @if (file()?.web; as web) { · <a [href]="web" target="_blank" rel="noopener">{{ i18n.t('ops.openSource') }}</a> }</p>
    } @else if (problem(); as text) {
      <p class="note error">{{ text }}</p>
    }`,
  styles: `
    .code-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 8px; flex-wrap: wrap; }
    .actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; font-weight: 600; }
    .note { margin: 0 0 8px; }
    .line { display: block; white-space: pre; }
    .line.mark { background: var(--accent-soft); }
    .number { display: inline-block; min-width: 3.5em; padding-right: 1em; text-align: right; color: var(--muted); user-select: none; }`,
})
export class SourceCode {
  /** The application, or the frontend of a component or service. */
  readonly app = input<string>('');
  /** The qualified name of the type, or the class name of the component or service. */
  readonly id = input<string>('');
  /** A file of a copy of the deliveries instead of a type; its line is marked. */
  readonly file = input<SourceLink | undefined>(undefined);
  /** The line to show; the line of the declaration when not given. */
  readonly line = input<number | undefined>(undefined);
  /** Loads the code at once instead of on request. */
  readonly auto = input(false);
  /** Shows only the lines around the line. */
  readonly excerpt = input(false);
  /** Shows the heading "Code". */
  readonly heading = input(true);

  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly preferences = inject(Preferences);
  protected readonly source = signal<Source | undefined>(undefined);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly loading = signal(false);
  protected readonly opening = signal(false);
  /** What came of the last "open in IDE". */
  protected readonly ideNote = signal<{ ok: boolean; text: string } | undefined>(undefined);

  protected readonly focus = computed(() => this.line() ?? (this.file()?.line || undefined) ?? this.source()?.line
    ?? 1);
  private readonly all = computed(() => (this.source()?.text ?? '').split(/\r?\n/));
  protected readonly first = computed(() => this.excerpt() ? Math.max(1, this.focus() - BEFORE) : 1);
  protected readonly last = computed(() => this.excerpt() ? Math.min(this.all().length, this.focus() + AFTER)
    : this.all().length);
  protected readonly lines = computed(() => this.all().slice(this.first() - 1, this.last())
    .map((text, index) => ({ number: this.first() + index, text })));

  constructor() {
    effect(() => {
      this.app();
      this.id();
      this.file();
      untracked(() => {
        this.source.set(undefined);
        this.problem.set(undefined);
        this.ideNote.set(undefined);
        if (this.auto()) {
          this.show();
        }
      });
    });
  }

  protected show(): void {
    this.loading.set(true);
    const file = this.file();
    const loaded: Promise<Source> = file
      ? this.api.deploymentSource(file.repository, file.ref, file.path).then((source) => ({ path: source.path,
        text: source.text, line: Math.max(1, file.line) }))
      : this.api.source(this.app(), this.id());
    loaded.then((source) => {
      this.loading.set(false);
      this.source.set(source);
    }, (error: unknown) => {
      this.loading.set(false);
      this.problem.set(problemOf(error).detail);
    });
  }

  protected hide(): void {
    this.source.set(undefined);
  }

  /** Asks the server to open the source in the chosen development environment; says where it opened or why not. */
  protected openInIde(): void {
    this.opening.set(true);
    this.ideNote.set(undefined);
    const file = this.file();
    const opening = file
      ? this.api.openDeploymentSource(file.repository, file.ref, file.path, file.line, this.preferences.ide())
      : this.api.openInIde(this.app(), this.id(), this.preferences.ide());
    opening.then((opened) => {
      this.opening.set(false);
      this.ideNote.set(opened.opened ? { ok: true, text: this.i18n.t('ideOpened').replace('{0}', opened.ide) }
        : { ok: false, text: this.i18n.t('ideNotFound').replace('{0}', opened.ide) });
    }, (error: unknown) => {
      this.opening.set(false);
      this.ideNote.set({ ok: false, text: problemOf(error).detail });
    });
  }
}
