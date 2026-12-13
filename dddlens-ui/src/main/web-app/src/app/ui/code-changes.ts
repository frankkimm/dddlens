import { Component, effect, inject, input, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { CodeChanges, CodeDiff, CodeFile, ProjectChanges } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { WhenPipe } from './format';
import { Excerpt } from './excerpt';
import { CODE } from '../core/comparison';

const REASONS: Record<string, TextKey> = {
  NO_REVISION: 'codeNoRevision', NO_REPOSITORY: 'codeNoRepository', UNKNOWN_COMMIT: 'codeUnknownCommit',
};

/**
 * The changes of the code of the documented projects between two states of the workspace: per project the commits
 * in between and the files changed in total; a file opens its difference.
 */
@Component({
  selector: 'dl-code-changes',
  imports: [Excerpt, WhenPipe],
  template: `
    @if (problem(); as p) {
      <p class="note error" role="alert">{{ p }}</p>
    } @else if (changes(); as c) {
      @for (project of c.projects; track project.ref.id) {
        <section class="project" [attr.aria-label]="i18n.t('codeChanges') + ' ' + project.ref.label">
          <h3>{{ project.ref.label }}
            @if (project.fromCommit && project.toCommit && !project.reason) {
              <small class="sub"><code>{{ short(project.fromCommit) }}</code> → <code>{{ short(project.toCommit) }}</code></small>
            }
          </h3>
          @if (project.reason) {
            <p class="sub">{{ i18n.t(reasonKey(project.reason)) }}</p>
          } @else if (project.commits.length === 0 && project.files.length === 0) {
            <p class="sub">{{ i18n.t('codeNoChanges') }}</p>
          } @else {
            <h4>{{ project.commits.length }}{{ project.more ? '+' : '' }} {{ i18n.t('commits') }}</h4>
            <ul class="commits">
              @for (commit of project.commits; track commit.id) {
                <li><code>{{ short(commit.id) }}</code> <span class="sub">{{ commit.time | when }} · {{ commit.author }}</span> {{ commit.subject }}</li>
              }
            </ul>
            @if (project.more) { <p class="sub">{{ i18n.t('codeMoreCommits') }}</p> }
            <h4>{{ project.files.length }} {{ i18n.t('changedFiles') }}</h4>
            <ul class="files">
              @for (file of project.files; track file.path) {
                <li>
                  <button class="link" type="button" [attr.aria-expanded]="isOpen(project, file)" (click)="toggle(project, file)">
                    <span class="mono">{{ file.path }}</span></button>
                  <span class="counts">@if (file.added === null) { {{ i18n.t('binaryFile') }} } @else {
                    <span class="added">+{{ file.added }}</span> <span class="removed">−{{ file.removed }}</span> }</span>
                  @if (isOpen(project, file)) {
                    @if (diffs()[key(project, file)]; as d) { <dl-excerpt [lines]="d.excerpt" /> }
                    @else { <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div> }
                  }
                </li>
              }
            </ul>
          }
        </section>
      }
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .project { margin-top: 8px; }
    .project h3 { font-size: 14px; margin: 8px 0 4px; display: flex; gap: 8px; align-items: baseline; flex-wrap: wrap; }
    .project h4 { font-size: 13px; margin: 8px 0 4px; }
    .commits, .files { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 3px; }
    .commits li { overflow-wrap: anywhere; }
    .files .counts { margin-left: 8px; font-family: var(--mono); font-size: 12px; }
    .added { color: var(--new); }
    .removed { color: var(--del); }
    .link { background: none; border: 0; padding: 0; color: var(--accent-text); cursor: pointer; text-align: left; }
    .link:hover { text-decoration: underline; }`,
})
export class CodeChangesList {
  /** The application; none for all. */
  readonly app = input<string>();
  readonly from = input.required<string>();
  readonly to = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly changes = signal<CodeChanges | undefined>(undefined);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly diffs = signal<Record<string, CodeDiff>>({});
  private readonly open = signal<ReadonlySet<string>>(new Set());

  constructor() {
    effect(() => {
      const [app, from, to] = [this.app(), this.from(), this.to()];
      this.changes.set(undefined);
      this.problem.set(undefined);
      this.open.set(new Set());
      if (from.startsWith(CODE) !== to.startsWith(CODE)) {
        // a state of the code against a recorded state has no commits of the same kind to compare
        return;
      }
      this.api.codeChanges(app, from, to).then((changes) => this.changes.set(changes),
        (error: unknown) => this.problem.set(problemOf(error).detail));
    });
  }

  protected short(commit: string): string {
    return commit.substring(0, 7);
  }

  protected reasonKey(reason: string): TextKey {
    return REASONS[reason] ?? 'codeNoRevision';
  }

  protected key(project: ProjectChanges, file: CodeFile): string {
    return project.ref.id + '\u0000' + file.path;
  }

  protected isOpen(project: ProjectChanges, file: CodeFile): boolean {
    return this.open().has(this.key(project, file));
  }

  protected toggle(project: ProjectChanges, file: CodeFile): void {
    const key = this.key(project, file);
    const next = new Set(this.open());
    if (next.has(key)) {
      next.delete(key);
    } else {
      next.add(key);
      if (!this.diffs()[key]) {
        this.api.codeDiff(project.ref.id, this.from(), this.to(), file.path).then(
          (diff) => this.diffs.update((all) => ({ ...all, [key]: diff })),
          (error: unknown) => this.problem.set(problemOf(error).detail));
      }
    }
    this.open.set(next);
  }
}
