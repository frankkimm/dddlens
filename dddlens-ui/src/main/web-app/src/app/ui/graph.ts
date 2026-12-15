import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ELK as Elk, ElkExtendedEdge, ElkNode } from 'elkjs/lib/elk-api';
import type { DiagramEdge, DiagramNode } from '../core/api/types';
import { I18n } from '../core/i18n';
import { routeOf } from '../core/routes';
import { NamePipe } from './format';
import { MarkTag } from './mark';

interface PlacedNode { node: DiagramNode; x: number; y: number; width: number; height: number; }
/** A line of the drawing; `mesh` holds the rules of network and mesh at the connection, shown beside it. */
export type GraphEdge = DiagramEdge & { mesh?: string[] };

interface PlacedEdge { points: string; dashed: boolean; label: string | null; lx: number; ly: number; mesh: string[]; }
interface Drawing { width: number; height: number; nodes: PlacedNode[]; groups: PlacedNode[]; edges: PlacedEdge[]; }

const BOX_WIDTH = 230;
const CHARS_PER_LINE = 27;
/** The note is set smaller than the title, so more characters fit on a line. */
const NOTE_CHARS_PER_LINE = 32;
/** ELK is large, so it is loaded with the first drawing and not with the start of the UI. */
let elk: Promise<Elk> | undefined;

function layouter(): Promise<Elk> {
  elk ??= import('elkjs/lib/elk.bundled.js').then((module) => new module.default());
  return elk;
}

/** Height of a box so that its wrapped title and its wrapped note fit, e.g. a long address of a queue. */
export function heightOf(node: DiagramNode): number {
  const lines = Math.max(1, Math.ceil(node.title.length / CHARS_PER_LINE));
  const noteLines = node.note ? Math.ceil(node.note.length / NOTE_CHARS_PER_LINE) : 0;
  return 16 + lines * 19 + noteLines * 16;
}

/** Arranges boxes and groups with ELK (layered); the lines run from the user to the used box. */
async function arrange(nodes: DiagramNode[], edges: GraphEdge[], direction: 'RIGHT' | 'DOWN'): Promise<Drawing> {
  const groups = nodes.filter((node) => node.style === 'AGGREGATE');
  const children = (group: string | null) => nodes
    .filter((node) => node.style !== 'AGGREGATE' && node.group === group)
    .map<ElkNode>((node) => ({ id: node.id, width: BOX_WIDTH, height: heightOf(node) }));
  const ids = new Set(nodes.filter((node) => node.style !== 'AGGREGATE').map((node) => node.id));
  const drawn = edges.filter((edge) => ids.has(edge.from) && ids.has(edge.to));
  const graph: ElkNode = {
    id: 'root',
    layoutOptions: {
      'elk.algorithm': 'layered', 'elk.direction': direction, 'elk.hierarchyHandling': 'INCLUDE_CHILDREN',
      'elk.spacing.nodeNode': '24', 'elk.layered.spacing.nodeNodeBetweenLayers': '56',
      'elk.spacing.edgeLabel': '4', 'elk.padding': '[top=12,left=12,bottom=12,right=12]',
    },
    children: [
      ...groups.map<ElkNode>((group) => ({
        id: group.id, layoutOptions: { 'elk.padding': '[top=30,left=12,bottom=12,right=12]' }, children: children(group.id),
      })),
      ...children(null),
    ],
    edges: drawn.map<ElkExtendedEdge>((edge, index) => ({ id: 'e' + index, sources: [edge.from], targets: [edge.to] })),
  };
  const result = await (await layouter()).layout(graph);
  const byId = new Map(nodes.map((node) => [node.id, node]));
  const placed: PlacedNode[] = [];
  const placedGroups: PlacedNode[] = [];
  for (const child of result.children ?? []) {
    const node = byId.get(child.id)!;
    const entry = { node, x: child.x ?? 0, y: child.y ?? 0, width: child.width ?? 0, height: child.height ?? 0 };
    if (node.style === 'AGGREGATE') {
      placedGroups.push(entry);
      for (const inner of child.children ?? []) {
        placed.push({ node: byId.get(inner.id)!, x: entry.x + (inner.x ?? 0), y: entry.y + (inner.y ?? 0),
          width: inner.width ?? BOX_WIDTH, height: inner.height ?? 0 });
      }
    } else {
      placed.push(entry);
    }
  }
  const edgesById = new Map(drawn.map((edge, index) => ['e' + index, edge]));
  const placedEdges: PlacedEdge[] = (result.edges ?? []).flatMap((edge) => (edge.sections ?? []).map((section) => {
    // with hierarchy, the points of a line are relative to the box that contains it
    const container = (edge as { container?: string }).container;
    const offset = container && container !== 'root' ? placedGroups.find((group) => group.node.id === container) : undefined;
    const dx = offset?.x ?? 0;
    const dy = offset?.y ?? 0;
    const points = [section.startPoint, ...(section.bendPoints ?? []), section.endPoint].map((p) => ({ x: p.x + dx, y: p.y + dy }));
    const middle = points[Math.floor(points.length / 2)];
    const source = edgesById.get(edge.id);
    return { points: points.map((p) => `${p.x},${p.y}`).join(' '), dashed: source?.dashed ?? false,
      label: source?.label ?? null, lx: middle.x + 4, ly: middle.y - 4, mesh: source?.mesh ?? [] };
  }));
  return { width: result.width ?? 0, height: result.height ?? 0, nodes: placed, groups: placedGroups, edges: placedEdges };
}

/**
 * A drawing of boxes and arrows, arranged by ELK: groups (an aggregate) hold boxes, every box and group leads to its
 * view, arrows point from the user to the used box, dashed arrows mark weaker relations. The boxes stay links in the
 * order of the data, so the drawing can be used with the keyboard and a screen reader.
 */
@Component({
  selector: 'dl-graph',
  imports: [RouterLink, NamePipe, MarkTag],
  template: `
    <div class="scroll-x" role="group" tabindex="0" [attr.aria-label]="label()">
      @if (drawing(); as d) {
        <div class="diagram" [style.width.px]="d.width" [style.height.px]="d.height">
          <!-- frames first: on top of the lines their background would hide the lines inside them -->
          @for (group of d.groups; track group.node.id) {
            <a class="group" [routerLink]="link(group.node)" [style.left.px]="group.x" [style.top.px]="group.y"
              [style.width.px]="group.width" [style.height.px]="group.height"><span>{{ group.node.title }} <dl-mark [ref]="group.node.ref" /></span></a>
          }
          <svg [attr.width]="d.width" [attr.height]="d.height" aria-hidden="true">
            <defs><marker [attr.id]="marker" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="currentColor"></path></marker></defs>
            @for (edge of d.edges; track $index) {
              <polyline [attr.points]="edge.points" fill="none" stroke="currentColor" stroke-width="1.4"
                [attr.stroke-dasharray]="edge.dashed ? '5 4' : null" [attr.marker-end]="'url(#' + marker + ')'"></polyline>
              @if (edge.label) { <text [attr.x]="edge.lx" [attr.y]="edge.ly" class="edge-label">{{ edge.label | name }}</text> }
            }
          </svg>
          @for (edge of d.edges; track $index) {
            @if (edge.mesh.length > 0) {
              <span class="edge-mesh" [style.left.px]="edge.lx" [style.top.px]="edge.ly + 4" [attr.title]="edge.mesh.join('\\n')">{{ edge.mesh[0] }}@if (edge.mesh.length > 1) { (+{{ edge.mesh.length - 1 }}) }</span>
            }
          }
          @for (placed of d.nodes; track placed.node.id) {
            <a [class]="'box node ' + placed.node.style.toLowerCase() + (placed.node.systemColor ? ' in-system' : '')" [routerLink]="link(placed.node)"
              [style.left.px]="placed.x" [style.top.px]="placed.y" [style.width.px]="placed.width" [style.height.px]="placed.height"
              [style.--system-color]="placed.node.systemColor" [attr.title]="placed.node.systemTitle ? i18n.t('systemOf') + ': ' + placed.node.systemTitle : null">
              <span>{{ placed.node.title }} <dl-mark [ref]="placed.node.ref" /></span>@if (placed.node.note) { <small>{{ placed.node.note | name }}</small> }
            </a>
          }
        </div>
      } @else if (nodes().length > 0) {
        <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
      }
    </div>`,
  styles: `
    .diagram { position: relative; color: var(--muted); }
    .diagram svg { position: absolute; left: 0; top: 0; overflow: visible; pointer-events: none; }
    .edge-label { font-size: 11px; fill: var(--fg); paint-order: stroke; stroke: var(--surface); stroke-width: 3px; }
    .edge-mesh { position: absolute; z-index: 1; max-width: 220px; font-size: 10px; line-height: 1.2; padding: 1px 4px; border: 1px solid var(--accent); border-radius: 4px; background: var(--surface); color: var(--accent-text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .group { position: absolute; border: 1.5px dashed var(--accent); border-radius: var(--radius-card); background: var(--accent-soft); text-decoration: none; }
    .group span { position: absolute; left: 10px; top: 6px; font-size: 11px; font-weight: 600; text-transform: uppercase; letter-spacing: .05em; color: var(--accent-text); }
    .node { position: absolute; justify-content: center; overflow: hidden; }
    .node small { overflow-wrap: anywhere; text-align: center; }
    .node.root, .node.application { border-color: var(--accent); font-weight: 600; }
    .node.use_case, .node.caller { background: var(--bg); }
    .node.neighbour, .node.planned { border-style: dashed; background: var(--bg); }
    .node.external { background: var(--bg); }
    /* the outline in the color of the system of the box; planned boxes keep their dashed line */
    .node.in-system { border-width: 3px; border-color: var(--system-color); }
    /* the colors are dark for the light theme; on a dark surface they are lightened to stay visible */
    :host-context([data-theme='dark']) .node.in-system { border-color: color-mix(in srgb, var(--system-color) 55%, white); }
    @media (prefers-color-scheme: dark) { :host-context(html:not([data-theme='light'])) .node.in-system { border-color: color-mix(in srgb, var(--system-color) 55%, white); } }`,
})
export class Graph {
  readonly nodes = input.required<DiagramNode[]>();
  readonly edges = input.required<GraphEdge[]>();
  readonly label = input.required<string>();
  readonly direction = input<'RIGHT' | 'DOWN'>('RIGHT');
  protected readonly i18n = inject(I18n);
  protected readonly drawing = signal<Drawing | undefined>(undefined);
  /** Id of the arrow head, unique per drawing because ids are global in the page. */
  protected readonly marker = 'arrow-' + Math.random().toString(36).slice(2, 9);

  constructor() {
    effect(() => {
      const nodes = this.nodes();
      const edges = this.edges();
      const direction = this.direction();
      this.drawing.set(undefined);
      if (nodes.length > 0) {
        void arrange(nodes, edges, direction).then((drawing) => {
          if (this.nodes() === nodes && this.edges() === edges) {
            this.drawing.set(drawing);
          }
        });
      }
    });
  }

  protected link(node: DiagramNode): string[] {
    return routeOf(node.ref);
  }
}
