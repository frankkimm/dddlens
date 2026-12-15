import { Component, inject, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { MachineView } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { BrowseButton } from './browse-button';

/** A size in bytes as people read it, e.g. "12.3 MB". */
export function readableSize(bytes: number): string {
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit++;
  }
  return unit === 0 ? `${value} ${units[0]}` : `${value.toFixed(1)} ${units[unit]}`;
}

/**
 * Settings „This computer“ that need no workspace: the central folder of dddlens (~/.dddlens or DDDLENS_HOME) with its
 * caches and start scripts, and the local Maven repository.
 */
@Component({
  selector: 'dl-machine-folder',
  imports: [BrowseButton],
  template: `
    <section class="card" id="machine-folder" aria-labelledby="machine-folder-title">
      <h2 id="machine-folder-title" class="h3">{{ i18n.t('machineFolder') }}</h2>
      <p class="sub">{{ i18n.t('machineFolderIntro') }}</p>
      @if (view(); as m) {
        <div class="folder">
          <label for="machine-home">{{ i18n.t('machineHome') }}
            <small class="sub">{{ i18n.t(originKey(m.homeOrigin)) }}</small></label>
          <div class="with-browse">
            <input id="machine-home" class="field mono" [value]="home()" [placeholder]="m.home"
              (input)="home.set($any($event.target).value)">
            <dl-browse-button kind="directory" [label]="i18n.t('machineHome')" [start]="home() || m.home" (chosen)="home.set($event)" />
          </div>
          <p class="sub">{{ i18n.t('machineHomeUsed') }} <code>{{ m.home }}</code>
            @if (m.homeSetting && m.homeSetting !== m.home) { · {{ i18n.t('machineHomeNextStart') }} }</p>
          <div class="actions">
            <button class="btn primary" type="button" [disabled]="home().trim() === (m.homeSetting ?? '')"
              (click)="change({ home: home() })">{{ i18n.t('machineHomeSave') }}</button>
            @if (m.homeSetting) {
              <button class="btn" type="button" (click)="change({ home: '' })">{{ i18n.t('graphvizDotReset') }}</button>
            }
          </div>
        </div>
        <div class="folder">
          <label for="machine-maven">{{ i18n.t('machineMaven') }}
            <small class="sub">{{ i18n.t('machineMavenNote') }}</small></label>
          <div class="with-browse">
            <input id="machine-maven" class="field mono" [value]="maven()" [placeholder]="m.mavenRepositoryUsed"
              (input)="maven.set($any($event.target).value)">
            <dl-browse-button kind="directory" [label]="i18n.t('machineMaven')" [start]="maven() || m.mavenRepositoryUsed"
              (chosen)="maven.set($event)" />
          </div>
          <p class="sub">{{ i18n.t('graphvizUsed') }} <code>{{ m.mavenRepositoryUsed }}</code></p>
          <div class="actions">
            <button class="btn primary" type="button" [disabled]="maven().trim() === (m.mavenRepository ?? '')"
              (click)="change({ mavenRepository: maven() })">{{ i18n.t('graphvizDotSave') }}</button>
            @if (m.mavenRepository) {
              <button class="btn" type="button" (click)="change({ mavenRepository: '' })">{{ i18n.t('graphvizDotReset') }}</button>
            }
          </div>
        </div>
        <div class="folder">
          <span>{{ i18n.t('machineCache') }}</span>
          <p class="sub"><code>{{ m.cache }}</code> · <span data-testid="cache-size">{{ size(m.cacheBytes) }}</span></p>
          <div class="actions">
            <button class="btn" type="button" [disabled]="m.cacheBytes === 0" (click)="clear()">{{ i18n.t('machineCacheClear') }}</button>
          </div>
        </div>
        <div class="folder">
          <span>{{ i18n.t('machineScripts') }}</span>
          <p class="sub">{{ i18n.t('machineScriptsNote') }} <code>{{ m.bin }}</code></p>
          <div class="actions">
            <button class="btn" type="button" (click)="install()">{{ i18n.t('machineScriptsInstall') }}</button>
          </div>
          @if (m.scriptsWritten.length > 0) {
            <p class="note ok" role="status">{{ i18n.t('machineScriptsWritten') }}
              @for (script of m.scriptsWritten; track script) { <code>{{ script }}</code> }</p>
          }
          @if (m.scriptsRemoved?.length) {
            <p class="note ok" role="status">{{ i18n.t('machineScriptsRemoved') }}
              @for (script of m.scriptsRemoved; track script) { <code>{{ script }}</code> }</p>
          }
          @if (m.binOnPath) {
            <p class="sub">{{ i18n.t('machinePathDone') }}</p>
          } @else {
            <p class="sub">{{ i18n.t('machinePathHint') }}</p>
            <code class="command" data-testid="path-hint">{{ m.pathHint }}</code>
          }
        </div>
      } @else if (!problem()) {
        <div class="skeleton" role="status" [attr.aria-label]="i18n.t('loading')"></div>
      }
      @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
      @if (done(); as d) { <p class="note ok" role="status">{{ i18n.t(d) }}</p> }
    </section>`,
})
export class MachineFolder {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = signal<MachineView | undefined>(undefined);
  protected readonly home = signal('');
  protected readonly maven = signal('');
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly done = signal<TextKey | undefined>(undefined);

  constructor() {
    this.api.machine().then((view) => this.show(view), (error) => this.problem.set(problemOf(error).detail));
  }

  protected size(bytes: number): string {
    return readableSize(bytes);
  }

  protected originKey(origin: string): TextKey {
    return origin === 'environment' ? 'machineOriginEnvironment' : origin === 'property' ? 'machineOriginProperty'
      : origin === 'settings' ? 'machineOriginSettings' : 'machineOriginDefault';
  }

  protected change(change: { mavenRepository?: string; home?: string }): void {
    this.act(this.api.changeMachine(change), 'settingsSaved');
  }

  protected clear(): void {
    this.act(this.api.clearMachineCache(), 'machineCacheCleared');
  }

  protected install(): void {
    this.act(this.api.installStartScripts(), undefined);
  }

  private act(call: Promise<MachineView>, done: TextKey | undefined): void {
    this.problem.set(undefined);
    this.done.set(undefined);
    call.then((view) => {
      this.show(view);
      this.done.set(done);
    }, (error) => this.problem.set(problemOf(error).detail));
  }

  private show(view: MachineView): void {
    this.view.set(view);
    this.home.set(view.homeSetting ?? '');
    this.maven.set(view.mavenRepository ?? '');
  }
}
