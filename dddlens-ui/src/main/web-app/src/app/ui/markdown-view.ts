import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input } from '@angular/core';

/** A piece of text inside a line: plain, code or bold. */
export interface Span {
  readonly kind: 'text' | 'code' | 'bold';
  readonly text: string;
}

/** A block of a Markdown document as dddlens writes it. */
export type Block =
  | { readonly kind: 'heading'; readonly level: number; readonly spans: Span[]; readonly line: number; readonly text: string }
  | { readonly kind: 'paragraph'; readonly spans: Span[]; readonly line: number; readonly text: string }
  | { readonly kind: 'list'; readonly items: Span[][]; readonly line: number; readonly text: string }
  | { readonly kind: 'code'; readonly lines: string[]; readonly line: number; readonly text: string }
  | { readonly kind: 'table'; readonly head: Span[][]; readonly rows: Span[][][]; readonly line: number; readonly text: string };

/** Splits a line into plain text, `code` and **bold**. */
export function spans(text: string): Span[] {
  const result: Span[] = [];
  const pattern = /`([^`]+)`|\*\*([^*]+)\*\*/g;
  let at = 0;
  for (const match of text.matchAll(pattern)) {
    if (match.index > at) {
      result.push({ kind: 'text', text: text.slice(at, match.index) });
    }
    result.push(match[1] !== undefined ? { kind: 'code', text: match[1] } : { kind: 'bold', text: match[2] });
    at = match.index + match[0].length;
  }
  if (at < text.length) {
    result.push({ kind: 'text', text: text.slice(at) });
  }
  return result;
}

function cells(row: string): string[] {
  return row.trim().replace(/^\|/, '').replace(/\|$/, '').split(/(?<!\\)\|/).map((cell) => cell.trim().replace(/\\\|/g, '|'));
}

/**
 * Reads the Markdown dddlens writes into blocks: headings, tables, lists, fenced code and paragraphs. Nothing becomes
 * HTML of the page; links and other syntax stay text.
 */
export function blocks(markdown: string): Block[] {
  const lines = markdown.split(/\r?\n/);
  const result: Block[] = [];
  let i = 0;
  while (i < lines.length) {
    const line = lines[i];
    const number = i + 1;
    if (!line.trim()) {
      i++;
      continue;
    }
    const heading = /^(#{1,6})\s+(.*)$/.exec(line);
    if (heading) {
      result.push({ kind: 'heading', level: heading[1].length, spans: spans(heading[2]), line: number, text: heading[2] });
      i++;
      continue;
    }
    if (line.startsWith('```')) {
      const code: string[] = [];
      i++;
      while (i < lines.length && !lines[i].startsWith('```')) {
        code.push(lines[i++]);
      }
      i++;
      result.push({ kind: 'code', lines: code, line: number, text: code.join('\n') });
      continue;
    }
    if (line.trim().startsWith('|') && i + 1 < lines.length && /^\s*\|?\s*:?-{3,}/.test(lines[i + 1])) {
      const head = cells(line).map(spans);
      const rows: Span[][][] = [];
      const text: string[] = [line];
      i += 2;
      while (i < lines.length && lines[i].trim().startsWith('|')) {
        rows.push(cells(lines[i]).map(spans));
        text.push(lines[i]);
        i++;
      }
      result.push({ kind: 'table', head, rows, line: number, text: text.join('\n') });
      continue;
    }
    if (/^\s*([-*]|\d+\.)\s+/.test(line)) {
      const items: Span[][] = [];
      const text: string[] = [];
      while (i < lines.length && /^\s*([-*]|\d+\.)\s+/.test(lines[i])) {
        const item = lines[i].replace(/^\s*([-*]|\d+\.)\s+/, '');
        items.push(spans(item));
        text.push(item);
        i++;
      }
      result.push({ kind: 'list', items, line: number, text: text.join('\n') });
      continue;
    }
    const paragraph: string[] = [];
    while (i < lines.length && lines[i].trim() && !/^(#{1,6}\s|```|\s*\||\s*([-*]|\d+\.)\s)/.test(lines[i])) {
      paragraph.push(lines[i].trim());
      i++;
    }
    const text = paragraph.join(' ');
    result.push({ kind: 'paragraph', spans: spans(text), line: number, text });
  }
  return result;
}

/** Shows a Markdown report of dddlens formatted, a block marked by a search. */
@Component({
  selector: 'dl-markdown',
  template: `
    <div class="markdown">
      @for (block of parsed(); track block.line) {
        <div class="block" [class.marked]="block.line === marked()" [id]="'md-' + block.line">
          @switch (block.kind) {
            @case ('heading') {
              <div class="heading" [class]="'h' + $any(block).level" role="heading" [attr.aria-level]="$any(block).level + 1">
                <ng-container *ngTemplateOutlet="line; context: { $implicit: $any(block).spans }" /></div>
            }
            @case ('paragraph') { <p><ng-container *ngTemplateOutlet="line; context: { $implicit: $any(block).spans }" /></p> }
            @case ('list') {
              <ul>@for (item of $any(block).items; track $index) {
                <li><ng-container *ngTemplateOutlet="line; context: { $implicit: item }" /></li>
              }</ul>
            }
            @case ('code') { <pre><code>{{ $any(block).lines.join('\\n') }}</code></pre> }
            @case ('table') {
              <div class="scroll"><table class="list">
                <thead><tr>@for (cell of $any(block).head; track $index) {
                  <th scope="col"><ng-container *ngTemplateOutlet="line; context: { $implicit: cell }" /></th>
                }</tr></thead>
                <tbody>@for (row of $any(block).rows; track $index) {
                  <tr>@for (cell of row; track $index) {
                    <td><ng-container *ngTemplateOutlet="line; context: { $implicit: cell }" /></td>
                  }</tr>
                }</tbody>
              </table></div>
            }
          }
        </div>
      }
    </div>
    <ng-template #line let-parts>@for (part of parts; track $index) {@switch (part.kind) {@case ('code') {<code>{{ part.text }}</code>}@case ('bold') {<b>{{ part.text }}</b>}@default {<span>{{ part.text }}</span>}}}</ng-template>`,
  styles: `
    .markdown { line-height: 1.55; overflow-wrap: anywhere; }
    .block { border-radius: 6px; }
    .block.marked { background: var(--accent-soft); outline: 1px solid var(--accent); }
    .heading { font-weight: 650; margin: 14px 0 6px; }
    .h1 { font-size: 20px; } .h2 { font-size: 17px; } .h3 { font-size: 15px; } .h4, .h5, .h6 { font-size: 14px; }
    p { margin: 6px 0; }
    ul { margin: 6px 0; padding-left: 22px; }
    pre { background: var(--code); padding: 10px; border-radius: var(--radius-box); overflow-x: auto; font-size: 13px; }
    code { font-family: var(--mono); font-size: 13px; }
    .scroll { overflow-x: auto; margin: 6px 0; }
    table { border-collapse: collapse; font-size: 13px; }
    th, td { border: 1px solid var(--line); padding: 4px 8px; text-align: left; vertical-align: top; }`,
  imports: [NgTemplateOutlet],
})
export class MarkdownView {
  readonly text = input.required<string>();
  /** Line of the block to mark. */
  readonly marked = input<number>(0);
  protected readonly parsed = computed(() => blocks(this.text()));
}
