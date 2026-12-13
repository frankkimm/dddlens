import { Injectable, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { ApiService, problemOf } from './api/api.service';
import type { ComparisonView, Difference, ElementKind, ElementRef } from './api/types';
import { ViewState } from './view-state';

/** How an element differs between the compared states. */
export type Mark = 'ADDED' | 'REMOVED' | 'CHANGED';

/** Name of the state of the files in the folder. */
export const WORKING = 'WORKING';

/** Parameter of the address that carries a comparison, `from..to`, so that it survives every navigation. */
const PARAMETER = 'compare';

/** Prefix of a state of the code of one application, as a comparison of two states of its code leaves it. */
export const CODE = 'code:';

/**
 * A comparison of two states: lives in the address, stays while the user navigates until it is ended, and tells every
 * view which elements are new, removed or changed (spec 028, US5).
 */
@Injectable({ providedIn: 'root' })
export class Comparison {
  private readonly router = inject(Router);
  private readonly api = inject(ApiService);
  private readonly states = inject(ViewState);

  readonly result = signal<ComparisonView | undefined>(undefined);
  readonly problem = signal<string | undefined>(undefined);
  readonly loading = signal(false);
  /** The element of the view on screen, read from the address. */
  readonly subject = signal<ElementRef | undefined>(undefined);
  readonly from = this.states.from.asReadonly();
  readonly to = this.states.to.asReadonly();
  readonly removedView = this.states.removed.asReadonly();
  readonly active = computed(() => !!this.states.from() && !!this.states.to());

  private readonly byKey = computed(() => new Map((this.result()?.differences ?? [])
    .map((difference) => [keyOf(difference.ref), difference] as const)));

  constructor() {
    this.router.events.pipe(filter((event) => event instanceof NavigationEnd)).subscribe(() => this.sync());
  }

  /** Starts comparing two states and shows a view in the comparison. */
  start(from: string, to: string, target: string[]): void {
    void this.router.navigate(target, { queryParams: { [PARAMETER]: `${from}..${to}` } });
  }

  /** Ends the comparison; the views show the files in the folder again. */
  end(): void {
    this.states.from.set(undefined);
    this.states.to.set(undefined);
    this.states.removed.set(false);
    this.result.set(undefined);
    void this.router.navigate([], { queryParams: { [PARAMETER]: null }, queryParamsHandling: 'merge' });
  }

  /** The difference of an element itself. */
  difference(ref: ElementRef): Difference | undefined {
    return this.byKey().get(keyOf(ref));
  }

  /**
   * How an element differs: by its own difference, or as an element the element on screen gained or lost, e.g. a
   * table a use case reaches now.
   */
  mark(ref: ElementRef): Mark | undefined {
    if (!this.active()) {
      return undefined;
    }
    const own = this.difference(ref);
    if (own) {
      return own.change as Mark;
    }
    const subject = this.subject();
    const owner = subject ? this.difference(subject) : undefined;
    if (owner) {
      const key = keyOf(ref);
      if (owner.added.some((added) => keyOf(added) === key)) {
        return 'ADDED';
      }
      if (owner.removed.some((removed) => keyOf(removed) === key)) {
        return 'REMOVED';
      }
    }
    return undefined;
  }

  private sync(): void {
    const tree = this.router.parseUrl(this.router.url);
    this.subject.set(subjectOf(tree.root.children['primary']?.segments.map((segment) => segment.path) ?? []));
    const value = tree.queryParams[PARAMETER] as string | undefined;
    const pair = parse(value);
    if (!pair) {
      if (this.active()) {
        // keep comparing after a navigation without the parameter, until the user ends it
        void this.router.navigate([], { queryParams: { [PARAMETER]: `${this.states.from()}..${this.states.to()}` },
          queryParamsHandling: 'merge', replaceUrl: true });
      }
      return;
    }
    if (pair.from !== this.states.from() || pair.to !== this.states.to()) {
      this.states.from.set(pair.from);
      this.states.to.set(pair.to);
      this.load(pair.from, pair.to);
    }
  }

  private load(from: string, to: string): void {
    this.loading.set(true);
    this.problem.set(undefined);
    this.result.set(undefined);
    this.api.compare(from, to).then((result) => {
      if (this.states.from() === from && this.states.to() === to) {
        this.result.set(result);
        this.loading.set(false);
      }
    }, (error: unknown) => {
      this.problem.set(problemOf(error).detail);
      this.loading.set(false);
    });
  }
}

/** Short form of a state for texts: seven characters of a commit. */
export function shortState(state: string | undefined): string {
  if (state?.startsWith(CODE)) {
    // a state of the code of one application: code:<application>:<commit>
    const [, application, commit] = state.split(':');
    return `${application}@${(commit ?? '').substring(0, 7)}`;
  }
  return !state ? '' : state === WORKING ? state : state.substring(0, 7);
}

/** Key of an element, equal for equal elements of both states. */
export function keyOf(ref: ElementRef): string {
  return `${ref.kind}|${ref.application ?? ''}|${ref.id}`;
}

function parse(value: string | undefined): { from: string; to: string } | undefined {
  const parts = value?.split('..');
  return parts?.length === 2 && parts[0] && parts[1] ? { from: parts[0], to: parts[1] } : undefined;
}

/** The element of a view from its address, the inverse of `routeOf`. */
function subjectOf(path: string[]): ElementRef | undefined {
  const ref = (kind: ElementKind, application: string | null, id: string): ElementRef =>
    ({ kind, application, id, label: id });
  if (path[0] === 'system') {
    return ref('SYSTEM', null, 'system');
  }
  if (path[0] === 'reach' && path.length === 3) {
    return ref(path[1] === 'table' ? 'TABLE' : path[1] === 'channel' ? 'CHANNEL' : 'EXTERNAL', null, path[2]);
  }
  if (path[0] !== 'app' || path.length < 2) {
    return undefined;
  }
  if (path.length === 2) {
    return ref('APPLICATION', path[1], path[1]);
  }
  const kinds: Record<string, ElementKind> = { type: 'TYPE', part: 'PART', usecase: 'USE_CASE', interface: 'INTERFACE' };
  // an interface with a marked operation is still the interface
  const interfaceWithOperation = path.length === 6 && path[2] === 'interface' && path[4] === 'op';
  return (path.length === 4 || interfaceWithOperation) && kinds[path[2]] ? ref(kinds[path[2]], path[1], path[3]) : undefined;
}
