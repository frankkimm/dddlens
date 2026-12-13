import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { ApplicationFileContent, ApplicationFilesView } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { Page, appCrumbs } from '../core/page';
import { WhenPipe } from '../ui/format';
import { JsonHit, JsonNode, JsonTreeState, pathText, searchJson } from '../ui/json-tree';
import { MarkdownView, blocks } from '../ui/markdown-view';

/** Most hits of the search listed. */
const HIT_LIMIT = 200;

/** A line of YAML split into parts to colour. */
interface YamlLine {
  readonly number: number;
  /** Number of leading spaces, also of a list dash, for folding. */
  readonly depth: number;
  /** Number of the last line of the block this line opens; its own number if it opens none. */
  readonly end: number;
  readonly indent: string;
  readonly key: string;
  readonly rest: string;
  readonly comment: string;
}

/**
 * The files of an application to look at, read only: its configuration with highlighted YAML, the workspace file
 * and the JSON outputs of its last run as a tree with search. The address names the file and a search, so that other
 * pages can lead to a place, e.g. a type in the model export.
 */
@Component({
  selector: 'dl-files',
  imports: [JsonNode, WhenPipe, MarkdownView],
  providers: [JsonTreeState],
  template: `
    <div class="layout">
      <section class="card list" aria-labelledby="files-title">
        <h1 id="files-title" class="title">{{ i18n.t('filesTitle') }}</h1>
        @if (files(); as f) {
          <ul class="files">
            @for (file of f.files; track file.name) {
              <li>
                <button type="button" class="file" [class.current]="file.name === selected()"
                  [attr.aria-current]="file.name === selected() ? 'page' : null" [disabled]="file.bytes < 0"
                  (click)="select(file.name)">
                  <span class="name">{{ label(file.kind, file.name) }}</span>
                  <small class="sub path">{{ file.path }}</small>
                  <small class="sub">@if (file.bytes < 0) { {{ i18n.t('fileMissing') }} } @else {
                    {{ size(file.bytes) }}@if (file.modified) { · {{ file.modified | when }} } }</small>
                </button>
              </li>
            }
          </ul>
        } @else if (problem(); as p) {
          <p class="note error" role="alert">{{ p }}</p>
        } @else {
          <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
        }
      </section>
      <section class="card viewer" aria-live="polite" [attr.aria-label]="i18n.t('fileContent')">
        @if (content(); as c) {
          <div class="viewer-head">
            <h2>{{ label(c.kind, c.name) }}</h2>
            <code class="sub">{{ c.path }}</code>
          </div>
          @if (json(); as root) {
            <div class="tools">
              <label for="json-search" class="visually-hidden">{{ i18n.t('jsonSearch') }}</label>
              <input id="json-search" class="field" type="search" [placeholder]="i18n.t('jsonSearch')"
                [value]="query()" (input)="search($any($event.target).value)">
              <button type="button" class="btn small" (click)="tree.expandAll(root)">{{ i18n.t('expandAll') }}</button>
              <button type="button" class="btn small" (click)="tree.collapseAll()">{{ i18n.t('jsonCollapse') }}</button>
            </div>
            @if (query().trim()) {
              <p class="sub">{{ hitText() }}</p>
              @if (hits().length > 0) {
                <ul class="hits">
                  @for (hit of hits(); track $index) {
                    <li><button type="button" class="hit" [class.current]="tree.marked() === key(hit)" (click)="reveal(hit)">
                      <code>{{ key(hit) }}</code> <span class="sub">{{ hit.text }}</span></button></li>
                  }
                </ul>
              }
            }
            <div class="tree"><dl-json-node [value]="root" [path]="[]" /></div>
          } @else if (markdown(); as text) {
            <div class="tools">
              <label for="md-search" class="visually-hidden">{{ i18n.t('yamlSearch') }}</label>
              <input id="md-search" class="field" type="search" [placeholder]="i18n.t('yamlSearch')"
                [value]="query()" (input)="search($any($event.target).value)">
            </div>
            @if (query().trim()) {
              <p class="sub">{{ markdownHitText() }}</p>
              @if (markdownHits().length > 0) {
                <ul class="hits">
                  @for (hit of markdownHits(); track hit.line) {
                    <li><button type="button" class="hit" [class.current]="markedLine() === hit.line" (click)="revealBlock(hit.line)">
                      <code>{{ i18n.t('lineNumber') }} {{ hit.line }}</code> <span class="sub">{{ excerpt(hit.text) }}</span></button></li>
                  }
                </ul>
              }
            }
            <dl-markdown [text]="text" [marked]="markedLine()" />
          } @else if (yaml(); as lines) {
            <div class="tools">
              <label for="yaml-search" class="visually-hidden">{{ i18n.t('yamlSearch') }}</label>
              <input id="yaml-search" class="field" type="search" [placeholder]="i18n.t('yamlSearch')"
                [value]="query()" (input)="search($any($event.target).value)">
              <button type="button" class="btn small" (click)="folded.set(emptyFold)">{{ i18n.t('expandAll') }}</button>
              <button type="button" class="btn small" (click)="foldAll(lines)">{{ i18n.t('jsonCollapse') }}</button>
            </div>
            @if (query().trim()) {
              <p class="sub">{{ yamlHitText() }}</p>
              @if (yamlHits().length > 0) {
                <ul class="hits">
                  @for (hit of yamlHits(); track hit.number) {
                    <li><button type="button" class="hit" [class.current]="markedLine() === hit.number" (click)="revealLine(hit.number)">
                      <code>{{ i18n.t('lineNumber') }} {{ hit.number }}</code> <span class="sub">{{ (hit.key + hit.rest + hit.comment).trim() }}</span></button></li>
                  }
                </ul>
              }
            }
            <div class="yaml" tabindex="0" [attr.aria-label]="label(c.kind, c.name)">
              @for (line of visible(); track line.number) {
                <div class="line" [class.marked]="line.number === markedLine()" [id]="'line-' + line.number"><span class="number" aria-hidden="true">{{ line.number }}</span>@if (line.end > line.number) {<button type="button" class="fold" [attr.aria-expanded]="!folded().has(line.number)" [attr.aria-label]="(folded().has(line.number) ? i18n.t('expand') : i18n.t('collapse')) + ' ' + line.number" (click)="fold(line.number)">{{ folded().has(line.number) ? '▸' : '▾' }}</button>} @else {<span class="fold" aria-hidden="true"></span>}{{ line.indent }}<span class="key">{{ line.key }}</span>{{ line.rest }}<span class="comment">{{ line.comment }}</span>@if (folded().has(line.number)) {<span class="summary"> … {{ line.end - line.number }} {{ i18n.t('lines') }}</span>}</div>
              }
            </div>
          } @else {
            <pre class="plain" tabindex="0"><code>{{ c.content }}</code></pre>
          }
        } @else if (contentProblem(); as p) {
          <p class="note error" role="alert">{{ p }}</p>
        } @else if (selected()) {
          <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
        }
      </section>
    </div>`,
  styles: `
    .layout { display: grid; grid-template-columns: minmax(220px, 320px) minmax(0, 1fr); gap: 16px; align-items: start; }
    @media (max-width: 860px) { .layout { grid-template-columns: minmax(0, 1fr); } }
    .title { font-size: 20px; margin: 0 0 10px; }
    .files { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 4px; }
    .file { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; width: 100%; text-align: left;
      border: 1px solid transparent; border-radius: var(--radius-box); background: none; padding: 8px 10px;
      cursor: pointer; font: inherit; color: inherit; }
    .file:hover:not(:disabled) { background: var(--hover); }
    .file.current { border-color: var(--accent); background: var(--accent-soft); }
    .file:disabled { cursor: default; opacity: .7; }
    .name { font-weight: 600; }
    .path { overflow-wrap: anywhere; }
    .viewer { min-width: 0; }
    .viewer-head { display: flex; flex-direction: column; gap: 2px; margin-bottom: 10px; }
    .viewer-head h2 { margin: 0; font-size: 17px; }
    .viewer-head code { overflow-wrap: anywhere; }
    .tools { display: flex; gap: 8px; align-items: center; margin-bottom: 8px; flex-wrap: wrap; }
    .tools .field { flex: 1; min-width: 180px; }
    .hits { list-style: none; margin: 0 0 10px; padding: 0; max-height: 220px; overflow-y: auto;
      border: 1px solid var(--line); border-radius: var(--radius-box); }
    .hit { width: 100%; text-align: left; border: 0; background: none; padding: 4px 10px; cursor: pointer; font: inherit;
      color: inherit; overflow-wrap: anywhere; }
    .hit:hover, .hit.current { background: var(--accent-soft); }
    .tree { overflow-x: auto; }
    pre { margin: 0; padding: 12px; background: var(--code); border-radius: var(--radius-box); overflow-x: auto;
      font-family: var(--mono); font-size: 13px; line-height: 1.6; }
    .line { display: block; }
    .yaml { padding: 12px; background: var(--code); border-radius: var(--radius-box); overflow-x: auto;
      font-family: var(--mono); font-size: 13px; line-height: 1.6; }
    .yaml .line { white-space: pre; }
    .fold { display: inline-block; width: 18px; border: 0; background: none; color: var(--muted); cursor: pointer;
      padding: 0; font: inherit; }
    .summary { color: var(--muted); }
    .line.marked { background: var(--accent-soft); }
    .number { display: inline-block; width: 3.5em; color: var(--muted); user-select: none; }
    .yaml .key { color: var(--accent-text); }
    .yaml .comment { color: var(--muted); font-style: italic; }`,
})
export class FilesPage {
  readonly app = input.required<string>();
  /** Name of the file to show, from the address. */
  readonly file = input<string | undefined>();
  /** Text to search in a JSON file, from the address. */
  readonly find = input<string | undefined>();
  /** Line to mark in a YAML file, from the address. */
  readonly line = input<string | undefined>();
  /** Place in the configuration to show, from the address: rule:<id>, class:<class> or part:<name>. */
  readonly at = input<string | undefined>();

  protected readonly i18n = inject(I18n);
  protected readonly tree = inject(JsonTreeState);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  protected readonly files = signal<ApplicationFilesView | undefined>(undefined);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly content = signal<ApplicationFileContent | undefined>(undefined);
  protected readonly contentProblem = signal<string | undefined>(undefined);
  protected readonly query = signal('');
  protected readonly selected = computed(() => {
    const files = this.files()?.files ?? [];
    const wanted = this.file();
    if (wanted === 'report') {
      return (files.find((f) => f.kind === 'output' && /^(report|bericht)\.md$/i.test(f.name) && f.bytes >= 0)
        ?? files.find((f) => f.kind === 'output' && f.name.toLowerCase().endsWith('.md') && f.bytes >= 0))?.name;
    }
    if (wanted === 'export') {
      return (files.find((f) => f.kind === 'output' && /^modell?\.json$/i.test(f.name) && f.bytes >= 0)
        ?? files.find((f) => f.kind === 'output' && f.bytes >= 0))?.name;
    }
    return wanted ?? files.find((f) => f.bytes >= 0)?.name;
  });

  protected readonly json = computed(() => {
    const content = this.content();
    if (!content || !content.name.toLowerCase().endsWith('.json')) {
      return undefined;
    }
    try {
      return JSON.parse(content.content) as unknown;
    } catch {
      return undefined;
    }
  });
  /** The text of a Markdown report, e.g. report.md. */
  protected readonly markdown = computed(() => {
    const content = this.content();
    return content && content.name.toLowerCase().endsWith('.md') ? content.content : undefined;
  });
  /** Blocks of the report containing the search. */
  protected readonly markdownHits = computed(() => {
    const needle = this.query().trim().toLowerCase();
    const text = this.markdown();
    if (!needle || text === undefined) {
      return [];
    }
    const found: { line: number; text: string }[] = [];
    for (const block of blocks(text)) {
      if (block.kind === 'table') {
        // a hit in a table is its row, so that a long table of findings leads to the right line
        block.text.split('\n').forEach((row, index) => {
          if (row.toLowerCase().includes(needle)) {
            found.push({ line: block.line, text: row });
          }
          void index;
        });
      } else if (block.text.toLowerCase().includes(needle)) {
        found.push({ line: block.line, text: block.text });
      }
    }
    return found.slice(0, HIT_LIMIT);
  });
  protected readonly markdownHitText = computed(() => {
    const count = this.markdownHits().length;
    return count === 0 ? this.i18n.t('jsonNoHits')
      : this.i18n.t(count >= HIT_LIMIT ? 'jsonManyHits' : 'jsonHits').replace('{0}', String(count));
  });
  protected readonly yaml = computed<YamlLine[] | undefined>(() => {
    const content = this.content();
    if (!content || content.name.toLowerCase().endsWith('.json') || content.name.toLowerCase().endsWith('.md')) {
      return undefined;
    }
    return foldable(content.content.split(/\r?\n/).map((text, index) => yamlLine(text, index + 1)));
  });
  protected readonly emptyFold: ReadonlySet<number> = new Set();
  /** Lines of the YAML whose blocks are folded. */
  protected readonly folded = signal<ReadonlySet<number>>(this.emptyFold);
  /** The lines of the YAML outside folded blocks. */
  protected readonly visible = computed(() => {
    const lines = this.yaml() ?? [];
    const folded = this.folded();
    const shown: YamlLine[] = [];
    let skipUntil = 0;
    for (const line of lines) {
      if (line.number <= skipUntil) {
        continue;
      }
      shown.push(line);
      if (folded.has(line.number)) {
        skipUntil = line.end;
      }
    }
    return shown;
  });
  /** Line of the YAML marked by a hit of the search; else the line from the address. */
  private readonly chosenLine = signal(0);
  protected readonly markedLine = computed(() => this.chosenLine() || Number(this.line() ?? 0));
  /** Lines of the YAML containing the search, in key, value or comment. */
  protected readonly yamlHits = computed(() => {
    const needle = this.query().trim().toLowerCase();
    if (!needle) {
      return [];
    }
    return (this.yaml() ?? []).filter((line) => (line.key + line.rest + line.comment).toLowerCase().includes(needle))
      .slice(0, HIT_LIMIT);
  });
  protected readonly yamlHitText = computed(() => {
    const count = this.yamlHits().length;
    return count === 0 ? this.i18n.t('jsonNoHits')
      : this.i18n.t(count >= HIT_LIMIT ? 'jsonManyHits' : 'jsonHits').replace('{0}', String(count));
  });
  protected readonly hits = computed<JsonHit[]>(() => {
    const root = this.json();
    return root === undefined ? [] : searchJson(root, this.query(), HIT_LIMIT);
  });
  protected readonly hitText = computed(() => {
    const count = this.hits().length;
    return count === 0 ? this.i18n.t('jsonNoHits')
      : this.i18n.t(count >= HIT_LIMIT ? 'jsonManyHits' : 'jsonHits').replace('{0}', String(count));
  });

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('filesTitle'), link: ['/app', this.app(), 'files'] }], 'helpFiles'));
    effect(() => {
      const app = this.app();
      this.files.set(undefined);
      this.api.applicationFiles(app).then((files) => this.files.set(files),
        (error: unknown) => this.problem.set(problemOf(error).detail));
    });
    effect(() => {
      const name = this.selected();
      const app = this.app();
      this.content.set(undefined);
      this.contentProblem.set(undefined);
      if (!name) {
        return;
      }
      this.api.applicationFile(app, name).then((content) => {
        this.folded.set(this.emptyFold);
        this.chosenLine.set(0);
        this.query.set('');
        this.content.set(content);
        this.tree.collapseAll();
        const find = this.find();
        if (find) {
          this.search(find);
          const first = this.hits()[0];
          if (first) {
            this.reveal(first);
          }
          const block = this.markdownHits()[0];
          if (block) {
            this.revealBlock(block.line);
          }
        }
        const place = this.at();
        const found = place ? locate(this.yaml() ?? [], place) : 0;
        if (found > 0) {
          this.revealLine(found);
        }
        const line = this.markedLine();
        if (line > 0 && found === 0) {
          setTimeout(() => document.getElementById('line-' + line)?.scrollIntoView({ block: 'center' }));
        }
      }, (error: unknown) => this.contentProblem.set(problemOf(error).detail));
    });
  }

  protected fold(number: number): void {
    const next = new Set(this.folded());
    if (next.has(number)) {
      next.delete(number);
    } else {
      next.add(number);
    }
    this.folded.set(next);
  }

  /** Folds every block of the top level. */
  protected foldAll(lines: readonly YamlLine[]): void {
    const top = Math.min(...lines.filter((line) => line.key || line.rest.trim()).map((line) => line.depth));
    this.folded.set(new Set(lines.filter((line) => line.end > line.number && line.depth === top)
      .map((line) => line.number)));
  }

  protected select(name: string): void {
    void this.router.navigate(['/app', this.app(), 'files'], { queryParams: { file: name } });
  }

  /** Marks a block of the report and scrolls to it. */
  protected revealBlock(line: number): void {
    this.chosenLine.set(line);
    setTimeout(() => document.getElementById('md-' + line)?.scrollIntoView({ block: 'center' }));
  }

  protected excerpt(text: string): string {
    return text.length > 160 ? text.slice(0, 157) + '…' : text;
  }

  /** Opens every block around a line of the YAML, marks it and scrolls to it. */
  protected revealLine(number: number): void {
    const lines = this.yaml() ?? [];
    const folded = new Set(this.folded());
    for (const line of lines) {
      if (line.number < number && line.end >= number) {
        folded.delete(line.number);
      }
    }
    this.folded.set(folded);
    this.chosenLine.set(number);
    setTimeout(() => document.getElementById('line-' + number)?.scrollIntoView({ block: 'center' }));
  }

  protected search(text: string): void {
    this.query.set(text);
  }

  protected reveal(hit: JsonHit): void {
    this.tree.reveal(hit.path);
    const anchor = 'json-' + pathText(hit.path).replace(/[^\w-]/g, '_');
    setTimeout(() => document.getElementById(anchor)?.scrollIntoView({ block: 'center' }));
  }

  protected key(hit: JsonHit): string {
    return pathText(hit.path);
  }

  protected label(kind: string, name: string): string {
    const labels: Record<string, TextKey> = { configuration: 'fileConfiguration', workspace: 'fileWorkspace' };
    return labels[kind] ? this.i18n.t(labels[kind]) : name;
  }

  protected size(bytes: number): string {
    return bytes < 1024 ? `${bytes} B` : bytes < 1024 * 1024 ? `${(bytes / 1024).toFixed(1)} KB`
      : `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }
}

/** Splits a line of YAML into indent, key, rest and comment; a simple reading that is enough to colour it. */
function yamlLine(text: string, number: number): YamlLine {
  const indent = /^\s*(- )?/.exec(text)?.[0] ?? '';
  let body = text.slice(indent.length);
  let comment = '';
  const hash = body.search(/(^|\s)#/);
  if (hash >= 0 && !/^['"]/.test(body)) {
    comment = body.slice(hash);
    body = body.slice(0, hash);
  }
  const key = /^[^\s:'"][^:]*:(?=\s|$)/.exec(body)?.[0] ?? '';
  return { number, depth: indent.length, end: number, indent, key, rest: body.slice(key.length), comment };
}

/**
 * Finds the line of a place in the configuration: a rule by its id in rules, a single assignment by its class in
 * classes (also written relative to the scope), a part by its name in partitions; 0 if there is none.
 */
function locate(lines: readonly YamlLine[], place: string): number {
  const colon = place.indexOf(':');
  const kind = place.slice(0, colon);
  const value = place.slice(colon + 1).trim();
  const section = { rule: 'rules', class: 'classes', part: 'partitions' }[kind];
  if (!section || !value) {
    return 0;
  }
  const head = lines.find((line) => line.depth === 0 && line.key === section + ':');
  if (!head) {
    return 0;
  }
  const field = { rule: 'id', class: 'class', part: 'name' }[kind as 'rule' | 'class' | 'part'];
  const pattern = new RegExp('(?:^|[{,\\s-])' + field + ':\\s*["\']?([^,}"\'\\s]+)');
  for (const line of lines) {
    if (line.number <= head.number || line.number > head.end) {
      continue;
    }
    const found = pattern.exec(line.key + line.rest)?.[1];
    if (found && (found === value || (kind === 'class' && value.endsWith('.' + found)))) {
      return line.number;
    }
  }
  return 0;
}

/** Finds for every line the end of the block it opens: the following lines indented deeper, comments and blank lines
 * within included. */
function foldable(lines: YamlLine[]): YamlLine[] {
  const content = (line: YamlLine) => (line.key + line.rest).trim() !== '';
  return lines.map((line, index) => {
    if (!content(line)) {
      return line;
    }
    let end = line.number;
    for (let next = index + 1; next < lines.length; next++) {
      if (!content(lines[next])) {
        continue;
      }
      if (lines[next].depth <= line.depth) {
        break;
      }
      end = lines[next].number;
    }
    return { ...line, end };
  });
}
