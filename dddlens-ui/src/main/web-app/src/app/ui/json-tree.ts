import { Component, Injectable, computed, inject, input, signal } from '@angular/core';
import { I18n } from '../core/i18n';

/** Path of a node: the keys and indexes from the root. */
export type JsonPath = readonly (string | number)[];

/** Text of a path, e.g. {@code types[3].name}. */
export function pathText(path: JsonPath): string {
  return path.map((part, i) => typeof part === 'number' ? `[${part}]` : (i === 0 ? part : `.${part}`)).join('');
}

/** Which nodes of a tree are open and which one is marked; shared by all nodes of one tree. */
@Injectable()
export class JsonTreeState {
  readonly open = signal<ReadonlySet<string>>(new Set(['']));
  readonly marked = signal<string | undefined>(undefined);

  isOpen(path: JsonPath): boolean {
    return this.open().has(pathText(path));
  }

  toggle(path: JsonPath): void {
    const key = pathText(path);
    const next = new Set(this.open());
    if (next.has(key)) {
      next.delete(key);
    } else {
      next.add(key);
    }
    this.open.set(next);
  }

  /** Opens every node on the way to a path and marks it. */
  reveal(path: JsonPath): void {
    const next = new Set(this.open());
    for (let i = 0; i < path.length; i++) {
      next.add(pathText(path.slice(0, i)));
    }
    this.open.set(next);
    this.marked.set(pathText(path));
  }

  /** Opens every object and array of a document. */
  expandAll(root: unknown): void {
    const open = new Set<string>(['']);
    const visit = (value: unknown, path: (string | number)[]): void => {
      if (value === null || typeof value !== 'object') {
        return;
      }
      open.add(pathText(path));
      const entries: [string | number, unknown][] = Array.isArray(value)
        ? value.map((item, index) => [index, item]) : Object.entries(value as Record<string, unknown>);
      for (const [key, item] of entries) {
        visit(item, [...path, key]);
      }
    };
    visit(root, []);
    this.open.set(open);
  }

  collapseAll(): void {
    this.open.set(new Set(['']));
    this.marked.set(undefined);
  }
}

/** Entries of an object or array shown at once; more appear on request so that big lists stay quick. */
const PAGE = 200;

/**
 * One node of a JSON document with its children; only open nodes render their children.
 */
@Component({
  selector: 'dl-json-node',
  template: `
    @let v = value();
    @if (isContainer(v)) {
      <div class="line" [class.marked]="state.marked() === id()" [attr.id]="anchor()">
        <button type="button" class="toggle" [attr.aria-expanded]="state.isOpen(path())"
          (click)="state.toggle(path())">{{ state.isOpen(path()) ? '▾' : '▸' }}</button>
        @if (name() !== undefined) { <span class="key">{{ name() }}</span><span class="punct">: </span> }
        <span class="punct">{{ isArray(v) ? '[' : '{' }}</span>
        @if (!state.isOpen(path())) {
          <span class="summary">{{ summary(v) }}</span><span class="punct">{{ isArray(v) ? ']' : '}' }}</span>
        }
      </div>
      @if (state.isOpen(path())) {
        <div class="children">
          @for (entry of entries(); track entry.key) {
            <dl-json-node [name]="entry.key" [value]="entry.value" [path]="childPath(entry.key)" />
          }
          @if (hidden() > 0) {
            <button type="button" class="more" (click)="shown.set(shown() + page)">{{ moreText() }}</button>
          }
        </div>
        <div class="line"><span class="punct">{{ isArray(v) ? ']' : '}' }}</span></div>
      }
    } @else {
      <div class="line leaf" [class.marked]="state.marked() === id()" [attr.id]="anchor()">
        @if (name() !== undefined) { <span class="key">{{ name() }}</span><span class="punct">: </span> }
        <span [class]="kind(v)">{{ text(v) }}</span>
      </div>
    }`,
  styles: `
    :host { display: block; }
    .line { font-family: var(--mono); font-size: 13px; line-height: 1.6; white-space: pre-wrap; overflow-wrap: anywhere;
      padding-left: 2px; border-radius: 4px; }
    .leaf { padding-left: 22px; }
    .marked { background: var(--accent-soft); outline: 1px solid var(--accent); }
    .children { padding-left: 18px; border-left: 1px dotted var(--line); margin-left: 8px; }
    .toggle { border: 0; background: none; color: var(--muted); cursor: pointer; width: 20px; padding: 0; font: inherit; }
    .key { color: var(--accent-text); }
    .punct, .summary { color: var(--muted); }
    .string { color: var(--new); }
    .number, .boolean { color: var(--warn); }
    .null { color: var(--muted); font-style: italic; }
    .more { margin: 4px 0 4px 22px; border: 0; background: none; color: var(--accent-text); cursor: pointer;
      text-decoration: underline; font: inherit; font-size: 13px; }`,
})
export class JsonNode {
  readonly name = input<string | number | undefined>(undefined);
  readonly value = input<unknown>(null);
  readonly path = input<JsonPath>([]);
  protected readonly state = inject(JsonTreeState);
  private readonly i18n = inject(I18n);
  protected readonly page = PAGE;
  protected readonly shown = signal(PAGE);
  protected readonly id = computed(() => pathText(this.path()));
  protected readonly anchor = computed(() => 'json-' + this.id().replace(/[^\w-]/g, '_'));

  private readonly all = computed(() => {
    const value = this.value();
    if (Array.isArray(value)) {
      return value.map((item, index) => ({ key: index as string | number, value: item as unknown }));
    }
    if (value && typeof value === 'object') {
      return Object.entries(value as Record<string, unknown>).map(([key, item]) => ({ key: key as string | number,
        value: item }));
    }
    return [];
  });
  protected readonly entries = computed(() => {
    const marked = this.state.marked();
    const all = this.all();
    // a marked entry behind the first page is shown, so that a hit of the search is never hidden
    const needed = marked ? all.findIndex((entry) => marked.startsWith(pathText(this.childPath(entry.key)))) : -1;
    return all.slice(0, Math.max(this.shown(), needed + 1));
  });
  protected readonly hidden = computed(() => this.all().length - this.entries().length);
  protected readonly moreText = computed(() => this.i18n.t('jsonMore').replace('{0}', String(this.hidden())));

  protected childPath(key: string | number): JsonPath {
    return [...this.path(), key];
  }

  protected isContainer(value: unknown): boolean {
    return value !== null && typeof value === 'object';
  }

  protected isArray(value: unknown): boolean {
    return Array.isArray(value);
  }

  protected summary(value: unknown): string {
    const count = Array.isArray(value) ? value.length : Object.keys(value as object).length;
    return ` ${count} ${Array.isArray(value) ? this.i18n.t('jsonItems') : this.i18n.t('jsonKeys')} `;
  }

  protected kind(value: unknown): string {
    return value === null ? 'null' : typeof value;
  }

  protected text(value: unknown): string {
    return typeof value === 'string' ? JSON.stringify(value) : String(value);
  }
}

/** A hit of the search: where it is and what matched. */
export interface JsonHit {
  readonly path: JsonPath;
  readonly text: string;
}

/** Finds keys and values containing a text, case-insensitive, at most a number of hits. */
export function searchJson(root: unknown, query: string, limit: number): JsonHit[] {
  const needle = query.trim().toLowerCase();
  const hits: JsonHit[] = [];
  if (!needle) {
    return hits;
  }
  const visit = (value: unknown, path: (string | number)[]): void => {
    if (hits.length >= limit) {
      return;
    }
    if (value !== null && typeof value === 'object') {
      const entries: [string | number, unknown][] = Array.isArray(value)
        ? value.map((item, index) => [index, item]) : Object.entries(value as Record<string, unknown>);
      for (const [key, item] of entries) {
        if (hits.length >= limit) {
          return;
        }
        const keyMatches = typeof key === 'string' && key.toLowerCase().includes(needle);
        const leaf = item === null || typeof item !== 'object';
        if (keyMatches || (leaf && String(item).toLowerCase().includes(needle))) {
          hits.push({ path: [...path, key], text: leaf ? `${key}: ${String(item)}` : String(key) });
        }
        visit(item, [...path, key]);
      }
    }
  };
  visit(root, []);
  return hits;
}
