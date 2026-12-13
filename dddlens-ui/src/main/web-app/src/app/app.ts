import { Component, ElementRef as DomRef, HostListener, computed, inject, signal, viewChild } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { ApiService } from './core/api/api.service';
import type { ElementRef, FileLink, SearchCount, SearchGroup, SearchHit } from './core/api/types';
import { I18n } from './core/i18n';
import { load } from './core/load';
import { Page } from './core/page';
import { Preferences } from './core/preferences';
import { routeOf } from './core/routes';
import { Runs } from './core/runs';
import { groupName, hitNote } from './core/search';
import { Comparison, shortState } from './core/comparison';
import { MarkTag } from './ui/mark';
import { RefLink } from './ui/ref-link';
import { CodeChangesList } from './ui/code-changes';
import { AccessPanel } from './ui/access-panel';
import { FixPanel } from './ui/fix-panel';
import { RulePanel } from './ui/rule-panel';
import { RunPanel, RunPanelState } from './ui/run-panel';

/** Heading of the hits of a kind in the search. */
/** An entry of the search that opens the list of all hits, for a group with further hits. */
interface AllHits {
  all: string;
  count: number;
}

/** The frame of every view: header with search, navigation, path and the column with help and files. */
@Component({
  selector: 'dl-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, FixPanel, AccessPanel, RulePanel, RunPanel, MarkTag, RefLink, CodeChangesList],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly i18n = inject(I18n);
  protected readonly page = inject(Page);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly preferences = inject(Preferences);
  protected readonly runs = inject(Runs);
  protected readonly runPanel = inject(RunPanelState);
  protected readonly comparison = inject(Comparison);
  /** The differences, those of the application on screen first. */
  protected readonly differences = computed(() => {
    const all = this.comparison.result()?.differences ?? [];
    const app = this.comparison.subject()?.application;
    return app ? [...all.filter((d) => d.ref.application === app), ...all.filter((d) => d.ref.application !== app)]
      : all;
  });
  /** Opens the history of the application on screen, or of the workspace, to choose two states to compare. */
  protected compare(): void {
    const app = /^\/app\/([^/?]+)/.exec(this.router.url)?.[1];
    void this.router.navigate(app ? ['/app', decodeURIComponent(app), 'history'] : ['/history']);
  }

  /** The application whose code changes the comparison shows; all of them for the system. */
  protected readonly comparedApp = computed(() => this.comparison.subject()?.application ?? undefined);

  private readonly navigations = toSignal(this.router.events.pipe(
    filter((event) => event instanceof NavigationEnd), map((_, index) => index)), { initialValue: 0 });
  protected readonly status = load(() => this.navigations(), () => this.api.status());
  protected readonly apps = computed(() => this.status.value()?.applications ?? []);
  /** The frontends of the workspace; they stand with the applications and lead to their views. */
  protected readonly frontends = computed(() => this.status.value()?.frontends ?? []);
  /** The processes of the process map; without processes the entry stays out of the navigation. */
  private readonly processMap = load(() => this.status.value()?.file ?? '', () => this.api.processMap(true));
  protected readonly processes = computed(() => this.processMap.value()?.processes.length ?? 0);
  protected readonly processCount = computed(() => this.i18n.t('processMapCount')
    .replace('{n}', String(this.processes())));
  /** The environments the operations view shows; without deliveries the entry stays out of the navigation. */
  private readonly deployment = load(() => this.status.value()?.file ?? '', () => this.api.deployment(true));
  protected readonly environments = computed(() => this.deployment.value()?.rows.length
    ? this.deployment.value()!.environments.length : 0);
  protected readonly environmentCount = computed(() => this.i18n.t('ops.environments')
    .replace('{n}', String(this.environments())));
  /** Without environments the entry still shows when the run reported findings about the deliveries, e.g. because
   * the extension for deliveries could not be loaded; the page explains them. */
  protected readonly operations = computed(() => this.environments() > 0
    || (this.deployment.value()?.findings.length ?? 0) > 0);

  protected readonly query = signal('');
  protected readonly groups = signal<SearchGroup[]>([]);
  /** Every choosable entry of the search in the order of the list: the hits and the links to further types. */
  private readonly entries = computed<(SearchHit | SearchCount | AllHits)[]>(() => this.groups()
    .flatMap((group) => [...group.hits, ...group.moreIn, ...this.allHits(group)]));
  /** Per group with further hits the entry that opens the list of all hits. */
  private readonly allEntries = new Map<string, AllHits>();
  protected readonly active = signal(-1);
  protected readonly searchOpen = computed(() => this.query().trim().length >= 2);
  private readonly searchField = viewChild<DomRef<HTMLInputElement>>('searchField');
  private searchCall = 0;

  constructor() {
    this.preferences.appearance();
    this.runs.resume();
    document.documentElement.lang = this.i18n.language();
  }

  protected navNote(card: { state: string; metrics?: { findings: number } | null }): string {
    switch (card.state) {
      case 'RUN_FAILED':
        return this.i18n.t('stateRunFailed');
      case 'NEVER_RUN':
        return this.i18n.t('stateNeverRun');
      case 'EXPORT_MISSING':
        return this.i18n.t('stateExportMissing');
      default:
        return `${card.metrics?.findings ?? 0} ${this.i18n.t('findings')}`;
    }
  }

  protected onSearch(value: string): void {
    this.query.set(value);
    this.active.set(-1);
    const call = ++this.searchCall;
    if (value.trim().length < 2) {
      this.groups.set([]);
      return;
    }
    this.api.search(value).then((result) => {
      if (call === this.searchCall) {
        this.groups.set(result.groups);
      }
    }, () => this.groups.set([]));
  }

  protected onSearchKey(event: KeyboardEvent): void {
    const entries = this.entries();
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      this.active.set(Math.min(this.active() + 1, entries.length - 1));
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      this.active.set(Math.max(this.active() - 1, 0));
    } else if (event.key === 'Enter' && entries.length > 0) {
      event.preventDefault();
      this.choose(Math.max(this.active(), 0));
    } else if (event.key === 'Escape') {
      this.clearSearch();
    }
  }

  protected go(ref: ElementRef): void {
    this.clearSearch();
    void this.router.navigate(routeOf(ref));
  }

  /** Position of an entry in the list, for the keyboard. */
  protected indexOf(entry: SearchHit | SearchCount | AllHits): number {
    return this.entries().indexOf(entry);
  }

  /** Opens a hit, or the list of types of an application filtered by the query. */
  protected choose(index: number): void {
    const entry = this.entries()[index];
    if (!entry) {
      return;
    }
    if ('ref' in entry) {
      this.go(entry.ref);
    } else if ('all' in entry) {
      const query = this.query().trim();
      this.clearSearch();
      void this.router.navigate(['/search'], { queryParams: { q: query }, fragment: 'group-' + entry.all });
    } else {
      const query = this.query().trim();
      this.clearSearch();
      void this.router.navigate(['/app', entry.application, 'types'], { queryParams: { q: query } });
    }
  }

  protected groupName(kind: string): string {
    return groupName(this.i18n, kind);
  }

  /** The entry that opens all hits, for a group with further hits that are not counted by application. */
  protected allHits(group: SearchGroup): AllHits[] {
    if (group.more === 0 || group.moreIn.length > 0) {
      return [];
    }
    const key = group.kind + '|' + (group.hits.length + group.more);
    let entry = this.allEntries.get(key);
    if (!entry) {
      entry = { all: group.kind, count: group.hits.length + group.more };
      this.allEntries.set(key, entry);
    }
    return [entry];
  }

  protected allText(entry: AllHits): string {
    return this.i18n.t('allHits').replace('{n}', String(entry.count));
  }

  /**
   * The second line of a hit: the role of a type, use case or interface, the classification of a part, the number of
   * use cases of an application or of those reaching a target, and the application it belongs to.
   */
  protected hitNote(hit: SearchHit): string {
    return hitNote(this.i18n, hit);
  }

  protected moreTypes(count: SearchCount): string {
    return this.i18n.t('moreTypesIn').replace('{n}', String(count.count)).replace('{app}', count.application);
  }

  protected moreText(more: number): string {
    return this.i18n.t('moreHits').replace('{n}', String(more));
  }

  private clearSearch(): void {
    this.query.set('');
    this.groups.set([]);
    this.active.set(-1);
  }

  @HostListener('document:keydown', ['$event'])
  protected onKey(event: KeyboardEvent): void {
    if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
      event.preventDefault();
      this.searchField()?.nativeElement.focus();
    }
  }

  protected short(state: string | undefined): string {
    return shortState(state);
  }

  /** The images of the view on screen: links that name an image from PlantUML or from nomnoml. */
  protected readonly pictures = computed(() => this.page.files().filter((file) => !!file.plantUml
    || (file.path ?? '').endsWith('.svg')));
  /** The other files of the view: pages, reports, the build log. */
  protected readonly documents = computed(() => this.page.files().filter((file) => !file.plantUml
    && !(file.path ?? '').endsWith('.svg')));
  /** Which links the images get: both forms unless chosen otherwise in the settings of this browser. */
  protected readonly diagramLinks = this.preferences.diagramLinks;

  /** The path of the image in the chosen form, or of the other form if this image does not exist in it. */
  protected imagePath(file: FileLink): string {
    return this.chosenPath(file) ?? file.plantUml ?? file.path ?? '';
  }

  protected chosenPath(file: FileLink): string | null {
    return this.diagramLinks() === 'nomnoml' ? file.path ?? null : file.plantUml ?? null;
  }

  protected otherForm(): string {
    return this.diagramLinks() === 'nomnoml' ? 'PlantUML' : 'nomnoml';
  }

  protected fileUrl(path: string): string {
    return this.api.fileUrl(path);
  }
}
