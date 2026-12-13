import { Component, DestroyRef, ElementRef, effect, inject, input, output, signal } from '@angular/core';
import { I18n } from '../core/i18n';
import { Preferences } from '../core/preferences';

/** What of bpmn-js the canvas uses. */
interface Viewer {
  importXML(xml: string): Promise<unknown>;
  get<T>(name: string): T;
  destroy(): void;
}

interface Canvas {
  zoom(level: 'fit-viewport' | number, center?: 'auto'): number;
  viewbox(box?: { x: number; y: number; width: number; height: number }): ViewBox;
  addMarker(element: string, marker: string): void;
  removeMarker(element: string, marker: string): void;
  scrollToElement(element: string): void;
}

/** The visible part of the drawing, the drawing itself (inner) and the size of the canvas (outer). */
interface ViewBox {
  scale: number;
  inner: { x: number; y: number; width: number; height: number };
  outer: { width: number; height: number };
}

/** A shape of the drawing with its place. */
interface Shape {
  type: string;
  x: number;
  y: number;
  width: number;
  height: number;
}

interface ElementRegistry {
  get(id: string): unknown;
  filter(test: (element: Shape) => boolean): Shape[];
}

interface Overlays {
  add(element: string, overlay: { position: { bottom?: number; left?: number }; html: HTMLElement }): string;
}

interface EventBus {
  on(event: string, callback: (event: { element: { id: string; type: string } }) => void): void;
}

/**
 * Draws a BPMN model with bpmn-js in the colors of the current appearance: in dark mode the renderer draws with the
 * colors of the page itself, so the drawing is not inverted by a filter. The chosen element is marked and centered;
 * a click on an element reports it; the systems a step calls are noted below it.
 */
@Component({
  selector: 'dl-bpmn',
  template: `
    @if (failure(); as message) {
      <p class="error" role="alert">{{ message }}</p>
    }
    <div class="canvas" role="group" [attr.aria-label]="label()"></div>`,
  styles: `
    .canvas { height: clamp(480px, 65vh, 760px); border: 1px solid var(--line); border-radius: var(--radius-box);
      background: var(--surface); }
    :host ::ng-deep .dl-selected .djs-visual > :first-child { stroke: var(--accent) !important;
      stroke-width: 3px !important; }
    :host ::ng-deep .dl-bound .djs-visual > :first-child { fill: var(--new-soft) !important; }
    :host ::ng-deep .dl-open .djs-visual > :first-child { fill: var(--warn-soft) !important; }
    :host ::ng-deep .dl-finding .djs-visual > :first-child { stroke: var(--del) !important;
      stroke-dasharray: 4 2; }
    :host ::ng-deep .djs-element { cursor: pointer; }
    :host ::ng-deep .dl-calls { font-size: 11px; white-space: nowrap; color: var(--fg); background: var(--surface);
      border: 1px solid var(--line); border-radius: 4px; padding: 0 4px; pointer-events: none; }`,
})
export class BpmnCanvas {
  /** The BPMN text. */
  readonly xml = input.required<string>();
  /** Text for assistive technology. */
  readonly label = input<string>('');
  /** The element to mark and center; none if empty. */
  readonly selected = input<string | undefined>(undefined);
  /** Elements handing work to code with a performer. */
  readonly bound = input<string[]>([]);
  /** Elements handing work to code without a performer. */
  readonly open = input<string[]>([]);
  /** Elements a finding names. */
  readonly finding = input<string[]>([]);
  /** Per element the systems its step calls, noted below the element. */
  readonly calls = input<Record<string, string>>({});
  /** Reports the element clicked. */
  readonly chosen = output<string>();

  protected readonly failure = signal<string | undefined>(undefined);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly preferences = inject(Preferences);
  private readonly i18n = inject(I18n);
  private viewer: Viewer | undefined;
  private marked: string | undefined;
  private readonly media = window.matchMedia?.('(prefers-color-scheme: dark)');
  private readonly scheme = signal(0);

  constructor() {
    const changed = () => this.scheme.update((count) => count + 1);
    this.media?.addEventListener?.('change', changed);
    inject(DestroyRef).onDestroy(() => {
      this.media?.removeEventListener?.('change', changed);
      this.viewer?.destroy();
    });
    effect(() => {
      const xml = this.xml();
      this.preferences.appearance();
      this.scheme();
      void this.draw(xml, this.bound(), this.open(), this.finding(), this.calls());
    });
    effect(() => this.mark(this.selected()));
  }

  private async draw(xml: string, bound: string[], open: string[], finding: string[],
    calls: Record<string, string>): Promise<void> {
    const container = this.host.nativeElement.querySelector('.canvas') as HTMLElement | null;
    if (!container) {
      return;
    }
    this.viewer?.destroy();
    this.viewer = undefined;
    this.marked = undefined;
    const style = getComputedStyle(document.documentElement);
    const color = (name: string, fallback: string) => style.getPropertyValue(name).trim() || fallback;
    const { default: NavigatedViewer } = await import('bpmn-js/lib/NavigatedViewer');
    const viewer = new NavigatedViewer({
      container,
      bpmnRenderer: {
        defaultFillColor: color('--surface', '#FFFFFF'),
        defaultStrokeColor: color('--fg', '#1C1C1A'),
        defaultLabelColor: color('--fg', '#1C1C1A'),
      },
    }) as unknown as Viewer;
    this.viewer = viewer;
    try {
      await viewer.importXML(xml);
      this.failure.set(undefined);
    } catch (error: unknown) {
      this.failure.set(this.i18n.t('processDrawingFailed') + ' ' + (error instanceof Error ? error.message : ''));
      return;
    }
    if (this.viewer !== viewer) {
      return;
    }
    const canvas = viewer.get<Canvas>('canvas');
    const registry = viewer.get<ElementRegistry>('elementRegistry');
    canvas.zoom('fit-viewport', 'auto');
    readable(canvas, registry);
    for (const id of bound) {
      if (registry.get(id)) canvas.addMarker(id, 'dl-bound');
    }
    for (const id of open) {
      if (registry.get(id)) canvas.addMarker(id, 'dl-open');
    }
    for (const id of finding) {
      if (registry.get(id)) canvas.addMarker(id, 'dl-finding');
    }
    const overlays = viewer.get<Overlays>('overlays');
    for (const [id, note] of Object.entries(calls)) {
      if (registry.get(id)) {
        const html = document.createElement('div');
        html.className = 'dl-calls';
        html.textContent = note;
        overlays.add(id, { position: { bottom: -4, left: 0 }, html });
      }
    }
    viewer.get<EventBus>('eventBus').on('element.click', (event) => {
      if (event.element.type !== 'bpmn:Process' && event.element.type !== 'bpmn:Collaboration') {
        this.chosen.emit(event.element.id);
      }
    });
    this.mark(this.selected());
  }

  private mark(id: string | undefined): void {
    const viewer = this.viewer;
    if (!viewer) {
      return;
    }
    const canvas = viewer.get<Canvas>('canvas');
    const registry = viewer.get<ElementRegistry>('elementRegistry');
    if (this.marked && registry.get(this.marked)) {
      canvas.removeMarker(this.marked, 'dl-selected');
    }
    this.marked = undefined;
    if (id && registry.get(id)) {
      canvas.addMarker(id, 'dl-selected');
      canvas.scrollToElement(id);
      this.marked = id;
    }
  }
}

/** Scale below which a fitted drawing gets too small to read. */
const READABLE = 0.5;

/**
 * A large model, fitted into the canvas, would shrink to a strip; it starts readable at its leftmost start event
 * instead, or without one at its upper left corner. Pools of other participants above the process stay out of view.
 */
function readable(canvas: Canvas, registry: ElementRegistry): void {
  const box = canvas.viewbox();
  if (box.scale >= READABLE) return;
  const width = box.outer.width / READABLE;
  const height = box.outer.height / READABLE;
  const start = registry.filter((element) => element.type === 'bpmn:StartEvent')
    .sort((a, b) => a.x - b.x)[0];
  const y = start ? start.y + start.height / 2 - height / 2 : box.inner.y - 20;
  canvas.viewbox({ x: Math.min(box.inner.x, (start?.x ?? box.inner.x) - 80) - 20, y, width, height });
}
