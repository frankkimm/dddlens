import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { Preferences } from '../core/preferences';
import { BrowseButton } from '../ui/browse-button';

/** Start page: leads to the system of the open workspace or lets the user open one. */
@Component({
  selector: 'dl-start',
  imports: [RouterLink, BrowseButton],
  template: `
    @if (status.value(); as status) {
      @if (!status.open || change()) {
        <div class="stack start">
          <div>
            <h1>{{ status.open ? i18n.t('changeWorkspaceTitle') : i18n.t('startTitle') }}</h1>
            @if (status.open) {
              <p class="sub">{{ i18n.t('openNow') }} <code>{{ status.file }}</code> ·
                <a routerLink="/system">{{ i18n.t('keepWorkspace') }}</a></p>
            } @else {
              <p class="sub">{{ i18n.t('startIntro') }}</p>
            }
          </div>
          <div class="grid2">
            <section class="card">
              <h2>{{ i18n.t('openWorkspace') }}</h2>
              <form (submit)="$event.preventDefault(); open(path())">
                <label for="ws-path" class="sub label">{{ i18n.t('workspaceFile') }}</label>
                <div class="with-browse">
                  <input id="ws-path" class="field wide" [value]="path()" (input)="path.set($any($event.target).value)"
                    placeholder="…/dddlens-workspace.yaml">
                  <dl-browse-button kind="yaml" [label]="i18n.t('workspaceFile')" [start]="path() || status.file"
                    (chosen)="path.set($event)" />
                </div>
                @if (error(); as error) { <p class="note error" role="alert">{{ error }}</p> }
                <button class="btn primary" type="submit" [disabled]="!path().trim()">{{ i18n.t('open') }}</button>
              </form>
              @if (preferences.recent().length > 0) {
                <h3 class="recent">{{ i18n.t('recent') }}</h3>
                @for (file of preferences.recent(); track file) {
                  <div class="row"><button class="linklike" type="button" (click)="open(file)">{{ file }}</button></div>
                }
              }
            </section>
            <section class="card">
              <h2>{{ i18n.t('newWorkspace') }}</h2>
              <p class="sub">{{ i18n.t('helpWizard') }}</p>
              <a class="btn primary" routerLink="/wizard">{{ i18n.t('startWizard') }}</a>
            </section>
          </div>
        </div>
      }
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .start h1 { font-size: 26px; margin-bottom: 6px; }
    form { display: flex; flex-direction: column; gap: 8px; margin-top: 10px; align-items: flex-start; }
    .wide { width: 100%; }
    .with-browse { display: flex; gap: 8px; width: 100%; align-items: center; }
    .with-browse .wide { flex: 1; min-width: 0; }
    .label { display: block; }
    .recent { margin-top: 16px; }
    .linklike { border: 0; background: none; color: var(--accent-text); text-decoration: underline; cursor: pointer; font: inherit; padding: 0; text-align: left; overflow-wrap: anywhere; }`,
})
export class StartView {
  protected readonly i18n = inject(I18n);
  protected readonly preferences = inject(Preferences);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  protected readonly status = load(() => 0, () => this.api.status());
  /** Set by the address when the user asks to change the open workspace. */
  readonly change = input<string | undefined>();
  protected readonly path = signal('');
  protected readonly error = signal<string | undefined>(undefined);

  constructor() {
    inject(Page).set([{ label: 'dddlens', link: ['/'] }], 'helpSystem');
    effect(() => {
      const status = this.status.value();
      if (status?.open && !untracked(() => this.change())) {
        const file = status.file;
        // untracked: remembering reads and writes the recent files, which would run this effect again
        untracked(() => {
          if (file) {
            this.preferences.remember(file);
          }
          void this.router.navigate(['/system'], { replaceUrl: true });
        });
      }
    });
  }

  protected open(path: string): void {
    this.error.set(undefined);
    this.api.openWorkspace(path.trim()).then(
      (status) => {
        if (status.file) {
          this.preferences.remember(status.file);
        }
        void this.router.navigate(['/system']);
      },
      (error: unknown) => this.error.set(problemOf(error).detail),
    );
  }
}
