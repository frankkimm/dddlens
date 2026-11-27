import { Component, computed, input, signal } from '@angular/core';

/** One point of a trend: a state and its value. */
export interface TrendPoint {
  label: string;
  value: number;
}

const WIDTH = 640;
const HEIGHT = 180;
const PAD = { left: 40, right: 16, top: 12, bottom: 24 };

/**
 * The development of one key figure over the states, oldest left: a 2px line with 8px markers, recessive grid, a
 * crosshair with a tooltip on hover. One series, so no legend; the title names the figure and the table beside it
 * holds every value.
 */
@Component({
  selector: 'dl-trend',
  template: `
    <figure class="trend">
      <svg [attr.viewBox]="'0 0 ' + width + ' ' + height" role="img" [attr.aria-label]="summary()"
        (mouseleave)="hover.set(-1)">
        @for (tick of ticks(); track tick.value) {
          <line class="grid" [attr.x1]="pad.left" [attr.x2]="width - pad.right" [attr.y1]="tick.y" [attr.y2]="tick.y" />
          <text class="axis" [attr.x]="pad.left - 6" [attr.y]="tick.y + 4" text-anchor="end">{{ tick.value }}</text>
        }
        @if (path()) { <path class="line" [attr.d]="path()" /> }
        @for (p of placed(); track $index; let i = $index) {
          <circle class="dot" [attr.cx]="p.x" [attr.cy]="p.y" r="4" />
          <rect class="hit" [attr.x]="p.x - step() / 2" [attr.y]="pad.top" [attr.width]="step()"
            [attr.height]="height - pad.top - pad.bottom" (mouseenter)="hover.set(i)" />
        }
        @if (hovered(); as h) {
          <line class="cross" [attr.x1]="h.x" [attr.x2]="h.x" [attr.y1]="pad.top" [attr.y2]="height - pad.bottom" />
          <circle class="dot active" [attr.cx]="h.x" [attr.cy]="h.y" r="5" />
        }
        @if (placed().length > 0) {
          <text class="axis" [attr.x]="placed()[0].x" [attr.y]="height - 6" text-anchor="start">{{ placed()[0].label }}</text>
          <text class="axis" [attr.x]="placed()[placed().length - 1].x" [attr.y]="height - 6" text-anchor="end">{{ placed()[placed().length - 1].label }}</text>
        }
      </svg>
      @if (hovered(); as h) {
        <div class="tip" role="status" [style.left.%]="h.x / width * 100"><b>{{ h.value }}</b> · {{ h.label }}</div>
      }
    </figure>`,
  styles: `
    .trend { position: relative; margin: 0; }
    svg { width: 100%; height: auto; display: block; }
    .grid { stroke: var(--line); stroke-width: 1; }
    .axis { fill: var(--muted); font-size: 11px; }
    .line { fill: none; stroke: var(--accent); stroke-width: 2; stroke-linejoin: round; stroke-linecap: round; }
    .dot { fill: var(--accent); stroke: var(--surface); stroke-width: 2; }
    .dot.active { stroke-width: 2.5; }
    .cross { stroke: var(--muted); stroke-width: 1; stroke-dasharray: 3 3; }
    .hit { fill: transparent; }
    .tip { position: absolute; top: 0; transform: translateX(-50%); background: var(--surface); color: var(--fg);
      border: 1px solid var(--line); border-radius: 6px; padding: 2px 8px; font-size: 12px; white-space: nowrap;
      pointer-events: none; }`,
})
export class Trend {
  /** The points, oldest first. */
  readonly points = input.required<TrendPoint[]>();
  /** Name of the figure, for the summary that screen readers announce. */
  readonly name = input.required<string>();

  protected readonly width = WIDTH;
  protected readonly height = HEIGHT;
  protected readonly pad = PAD;
  protected readonly hover = signal(-1);

  private readonly max = computed(() => Math.max(1, ...this.points().map((point) => point.value)));

  protected readonly step = computed(() => {
    const count = this.points().length;
    return count <= 1 ? WIDTH - PAD.left - PAD.right : (WIDTH - PAD.left - PAD.right) / (count - 1);
  });

  protected readonly placed = computed(() => {
    const points = this.points();
    const inner = WIDTH - PAD.left - PAD.right;
    return points.map((point, index) => ({
      ...point,
      x: points.length === 1 ? PAD.left + inner / 2 : PAD.left + index * this.step(),
      y: this.y(point.value),
    }));
  });

  protected readonly path = computed(() => this.placed()
    .map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' '));

  protected readonly ticks = computed(() => {
    const max = this.max();
    const middle = Math.round(max / 2);
    return [...new Set([0, middle, max])].map((value) => ({ value, y: this.y(value) }));
  });

  protected readonly hovered = computed(() => this.placed()[this.hover()]);

  protected readonly summary = computed(() => {
    const points = this.points();
    if (points.length === 0) {
      return this.name();
    }
    return `${this.name()}: ${points[0].value} (${points[0].label}) → ${points[points.length - 1].value} `
      + `(${points[points.length - 1].label})`;
  });

  private y(value: number): number {
    return PAD.top + (HEIGHT - PAD.top - PAD.bottom) * (1 - value / this.max());
  }
}
