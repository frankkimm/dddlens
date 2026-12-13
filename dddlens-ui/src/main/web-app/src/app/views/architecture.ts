import { Component, ElementRef as DomRef, computed, effect, inject, input, viewChild } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page, appCrumbs } from '../core/page';
import { ProblemNote } from '../ui/problem-note';

/** File names of the architecture page in the output folder of an application, in both naming schemes. */
const PAGES = ['/architecture.html', '/architektur.html'];

/**
 * The architecture page of an application as the last full run wrote it, embedded over the whole content area with
 * one scroll bar; it opens in full screen or in a tab of its own.
 */
@Component({
  selector: 'dl-architecture',
  imports: [ProblemNote],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value()) {
      @if (path(); as file) {
        <section class="frame" #frame>
          <div class="bar">
            <h1 class="title">{{ i18n.t('architecturePage') }}</h1>
            <span class="actions">
              <button class="btn small" type="button" (click)="fullscreen()">{{ i18n.t('fullscreen') }}</button>
              <a class="btn small" [href]="url(file)" target="_blank" rel="noopener">{{ i18n.t('openInTab') }}</a>
            </span>
          </div>
          <iframe [src]="safe(file)" [title]="i18n.t('architecturePage') + ' ' + app()"
            sandbox="allow-same-origin allow-popups allow-popups-to-escape-sandbox"></iframe>
        </section>
      } @else {
        <section class="card empty"><h1 class="title">{{ i18n.t('architecturePage') }}</h1>
          <p class="sub">{{ i18n.t('noArchitecturePage') }}</p></section>
      }
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .frame { display: flex; flex-direction: column; height: calc(100vh - 150px); min-height: 420px;
      background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius-card); overflow: hidden; }
    .frame:fullscreen { height: 100vh; border-radius: 0; }
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap;
      padding: 8px 12px; border-bottom: 1px solid var(--line); }
    .title { font-size: 16px; margin: 0; }
    .actions { display: flex; gap: 8px; }
    iframe { flex: 1; width: 100%; border: 0; background: #ffffff; }
    .empty { text-align: center; padding: 32px 16px; }`,
})
export class ArchitectureView {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly frame = viewChild<DomRef<HTMLElement>>('frame');
  protected readonly view = load(() => this.app(), (app) => this.api.application(app));
  /** The architecture page among the files of the application; none if the run wrote none. */
  protected readonly path = computed(() => this.view.value()?.files.map((file) => file.path ?? '')
    .find((file) => PAGES.some((name) => file.endsWith(name))));

  constructor() {
    const page = inject(Page);
    effect(() => page.set([...appCrumbs(this.i18n.t('system'), this.app()),
      { label: this.i18n.t('architecturePage'), link: ['/app', this.app(), 'architecture'] }], 'helpArchitecture'));
  }

  protected url(file: string): string {
    return this.api.fileUrl(file);
  }

  /** The address of the page for the frame; it comes from the server of this UI, so it is trusted. */
  protected safe(file: string): SafeResourceUrl {
    return this.sanitizer.bypassSecurityTrustResourceUrl(this.api.fileUrl(file));
  }

  protected fullscreen(): void {
    this.frame()?.nativeElement.requestFullscreen?.().catch(() => undefined);
  }
}
