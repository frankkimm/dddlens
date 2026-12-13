import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { CopiesView, SettingsView as WorkspaceSettings } from '../core/api/types';
import { I18n, Language, TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { Appearance, DiagramLinks, Ide, Preferences } from '../core/preferences';
import { BrowseButton } from '../ui/browse-button';
import { CliCommand } from '../ui/cli-command';
import { MachineFolder } from '../ui/machine-folder';

/** Personal settings, kept in the browser (concept, section 7). */
@Component({
  selector: 'dl-settings',
  imports: [BrowseButton, CliCommand, MachineFolder, RouterLink],
  template: `
    <div class="stack">
      <section class="card">
        <h1 class="title">{{ i18n.t('settings') }}</h1>
        <p class="sub">{{ i18n.t('personal') }}</p>
      </section>
      <section class="card form">
        <label for="language">{{ i18n.t('language') }}</label>
        <select id="language" class="field" (change)="i18n.use($any($event.target).value)">
          <option value="de" [selected]="i18n.language() === 'de'">Deutsch</option>
          <option value="en" [selected]="i18n.language() === 'en'">English</option>
        </select>
        <label for="appearance">{{ i18n.t('appearance') }}</label>
        <select id="appearance" class="field" (change)="appearance($any($event.target).value)">
          <option value="system" [selected]="preferences.appearance() === 'system'">{{ i18n.t('appearanceSystem') }}</option>
          <option value="light" [selected]="preferences.appearance() === 'light'">{{ i18n.t('appearanceLight') }}</option>
          <option value="dark" [selected]="preferences.appearance() === 'dark'">{{ i18n.t('appearanceDark') }}</option>
        </select>
        <label for="ide">{{ i18n.t('ide') }}</label>
        <select id="ide" class="field" (change)="ide($any($event.target).value)">
          <option value="idea" [selected]="preferences.ide() === 'idea'">IntelliJ IDEA</option>
          <option value="vscode" [selected]="preferences.ide() === 'vscode'">VS Code</option>
        </select>
        <label for="diagram-links">{{ i18n.t('diagramLinks') }}</label>
        <select id="diagram-links" class="field" (change)="diagramLinks($any($event.target).value)">
          <option value="both" [selected]="preferences.diagramLinks() === 'both'">{{ i18n.t('diagramLinksBoth') }}</option>
          <option value="nomnoml" [selected]="preferences.diagramLinks() === 'nomnoml'">nomnoml</option>
          <option value="plantuml" [selected]="preferences.diagramLinks() === 'plantuml'">PlantUML</option>
        </select>
      </section>
      <dl-machine-folder />
      @if (workspace.value(); as w) {
        <section class="card" aria-labelledby="ws-settings">
          <h2 id="ws-settings" class="h3">{{ i18n.t('workspaceSettings') }}</h2>
          <p class="sub mono">{{ w.file }}</p>
          <div class="form">
            <span>{{ i18n.t('repository') }}</span>
            <span>@if (w.repository) { <code>{{ w.repository }}</code> @if (w.branch) { · {{ w.branch }} } } @else { – }
              @if (w.blocked) { <small class="sub">{{ reasonText(w.blocked) }}</small> }</span>
            <span></span>
            <label class="check"><input type="checkbox" [checked]="recording()" (change)="recording.set(!recording())"> {{ i18n.t('settingRecording') }}</label>
            <span></span>
            <label class="check"><input type="checkbox" [checked]="quickRun()" (change)="quickRun.set(!quickRun())"> {{ i18n.t('settingQuickRun') }}</label>
            @if (w.buildDependencies !== null) {
              <span></span>
              <label class="check"><input type="checkbox" [checked]="buildDependencies()"
                (change)="buildDependencies.set(!buildDependencies())"> {{ i18n.t('settingBuildDependencies') }}
                <small class="sub">{{ i18n.t('settingBuildDependenciesNote') }}</small></label>
            }
            <label for="commit-template">{{ i18n.t('settingTemplate') }}</label>
            <input id="commit-template" class="field" [value]="template()" (input)="template.set($any($event.target).value)" placeholder="dddlens: {applications} @ {revision}">
          </div>
          @if (saveProblem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          @if (saved()) { <p class="note ok" role="status">{{ i18n.t('settingsSaved') }}</p> }
          <button class="btn primary" type="button" (click)="save(w)">{{ i18n.t('save') }}</button>
        </section>
        <section class="card" id="machine" aria-labelledby="machine-title">
          <h2 id="machine-title" class="h3">{{ i18n.t('machineSettings') }}</h2>
          <p class="sub">{{ i18n.t('machineSettingsNote') }} <code>{{ w.machineFile }}</code></p>
          <div class="folder">
            <label for="graphviz">{{ i18n.t('graphvizDot') }}
              <small class="sub">{{ i18n.t('graphvizDotNote') }}</small></label>
            <div class="with-browse">
              <input id="graphviz" class="field mono" [value]="dot()" [placeholder]="i18n.t('graphvizDotPlaceholder')"
                (input)="dot.set($any($event.target).value)">
              <dl-browse-button kind="program" [label]="i18n.t('graphvizDot')" [start]="dot() || w.graphvizUsed"
                (chosen)="dot.set($event)" />
            </div>
            <p class="sub">@if (w.graphvizUsed) { {{ i18n.t('graphvizUsed') }} <code>{{ w.graphvizUsed }}</code> } @else { {{ i18n.t('graphvizNone') }} }</p>
            <div class="actions">
              <button class="btn primary" type="button" [disabled]="dot().trim() === (w.graphvizDot ?? '')"
                (click)="saveDot(w, dot())">{{ i18n.t('graphvizDotSave') }}</button>
              @if (w.graphvizDot) {
                <button class="btn" type="button" (click)="saveDot(w, '')">{{ i18n.t('graphvizDotReset') }}</button>
              }
            </div>
            @if (dotProblem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
            @if (dotSaved()) { <p class="note ok" role="status">{{ i18n.t('graphvizDotSaved') }}</p> }
          </div>
          @let ideKey = preferences.ide() === 'idea' ? 'ideIdea' : 'ideVscode';
          @let ideSet = preferences.ide() === 'idea' ? w.intellij : w.vscode;
          @let ideUsed = preferences.ide() === 'idea' ? w.intellijUsed : w.vscodeUsed;
          <div class="folder">
            <label for="ide-program">{{ i18n.t(ideKey) }}
              <small class="sub">{{ i18n.t('ideProgramNote') }}</small></label>
            <div class="with-browse">
              <input id="ide-program" class="field mono" [value]="program()" [placeholder]="i18n.t('ideProgramPlaceholder')"
                (input)="program.set($any($event.target).value)">
              <dl-browse-button kind="program" [label]="i18n.t(ideKey)" [start]="program() || ideUsed"
                (chosen)="program.set($event)" />
            </div>
            <p class="sub">@if (ideUsed) { {{ i18n.t('graphvizUsed') }} <code>{{ ideUsed }}</code> } @else { {{ i18n.t('ideNone') }} }</p>
            <div class="actions">
              <button class="btn primary" type="button" [disabled]="program().trim() === (ideSet ?? '')"
                [attr.aria-label]="i18n.t('graphvizDotSave') + ': ' + i18n.t(ideKey)" (click)="saveProgram(w, program())">{{ i18n.t('graphvizDotSave') }}</button>
              @if (ideSet) {
                <button class="btn" type="button" (click)="saveProgram(w, '')">{{ i18n.t('graphvizDotReset') }}</button>
              }
            </div>
            @if (programProblem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
            @if (programSaved()) { <p class="note ok" role="status">{{ i18n.t('settingsSaved') }}</p> }
          </div>
          <div class="folder">
            <span>{{ i18n.t('serverLog') }}</span>
            <p class="sub">{{ i18n.t('serverLogNote') }} @if (logFile(); as file) { <code>{{ file }}</code> }
              <a routerLink="/log">{{ i18n.t('serverLog') }}</a></p>
          </div>
        </section>
        <section class="card" aria-labelledby="copies">
          <h2 id="copies" class="h3">{{ i18n.t('copiesTitle') }}</h2>
          <p class="sub">{{ i18n.t('copiesIntro') }}</p>
          <div class="folder">
            <label for="checkouts">{{ i18n.t('copiesFolder') }}
              <small class="sub">{{ w.checkoutsSet ? i18n.t('copiesFolderSet') : i18n.t('copiesFolderDefault') }}</small></label>
            <div class="with-browse">
              <input id="checkouts" class="field mono" [value]="folder()" (input)="folder.set($any($event.target).value)">
              <dl-browse-button kind="directory" [label]="i18n.t('copiesFolder')" [start]="folder()" (chosen)="folder.set($event)" />
            </div>
            <div class="actions">
              <button class="btn primary" type="button" [disabled]="!folder().trim() || folder().trim() === w.checkouts"
                (click)="saveFolder(w, folder())">{{ i18n.t('copiesFolderSave') }}</button>
              @if (w.checkoutsSet) {
                <button class="btn" type="button" (click)="saveFolder(w, '')">{{ i18n.t('copiesFolderReset') }}</button>
              }
            </div>
            @if (folderProblem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
            @if (folderSaved()) { <p class="note ok" role="status">{{ i18n.t('copiesFolderSaved') }}</p> }
          </div>
          @if (copies(); as c) {
            @if (c.copies.length === 0) {
              <p class="sub">{{ i18n.t('copiesNone') }}</p>
            } @else {
              <ul class="copies">
                @for (copy of c.copies; track copy.project + (copy.commit ?? '')) {
                  <li><b>{{ copy.project }}</b> <code>{{ (copy.commit ?? '?').substring(0, 12) }}</code> · {{ megabytes(copy.bytes) }}
                    · {{ i18n.t('copyUsed') }} {{ copy.lastUsed.substring(0, 16).replace('T', ' ') }}
                    @if (copy.fixed) { · <span class="tag">{{ i18n.t('copyFixed') }}</span> }</li>
                }
              </ul>
              <div class="actions">
                <button class="btn" type="button" [disabled]="c.removed === 0" (click)="clearCopies()">{{ i18n.t('copiesClear') }}</button>
                <button class="btn danger" type="button" (click)="confirmAll.set(true)">{{ i18n.t('copiesClearAll') }}</button>
              </div>
              @if (confirmAll()) {
                <div class="note warn" role="alertdialog" aria-labelledby="clear-all-question">
                  <p id="clear-all-question">{{ i18n.t('copiesClearAllQuestion') }}</p>
                  <div class="actions">
                    <button class="btn danger" type="button" (click)="clearAll()">{{ i18n.t('copiesClearAllConfirm') }}</button>
                    <button class="btn" type="button" (click)="confirmAll.set(false)">{{ i18n.t('cancel') }}</button>
                  </div>
                </div>
              }
            }
          }
          <dl-cli-command command="dddlens clean --workspace {workspace}" />
          <dl-cli-command command="dddlens clean --workspace {workspace} --all" />
        </section>
      }
    </div>`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 6px; font-weight: 600; }
    .check { display: flex; gap: 6px; align-items: center; }
    .folder { display: flex; flex-direction: column; gap: 6px; margin: 10px 0 14px; max-width: 760px; }
    .folder label { display: flex; flex-direction: column; gap: 2px; }
    .with-browse { display: flex; gap: 8px; align-items: center; }
    .with-browse .field { flex: 1; min-width: 0; }
    .actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .btn.danger { border-color: var(--del); color: var(--del); }
    .note.warn { margin-top: 8px; }
    .form { display: grid; grid-template-columns: minmax(120px, 200px) minmax(0, 320px); gap: 10px 16px; align-items: center; }`,
})
export class SettingsView {
  protected readonly i18n = inject(I18n);
  protected readonly preferences = inject(Preferences);
  private readonly api = inject(ApiService);
  protected readonly workspace = load(() => 0, () => this.api.settings());
  protected readonly recording = signal(true);
  protected readonly quickRun = signal(true);
  /** Whether runs fetch missing dependencies of charts. */
  protected readonly buildDependencies = signal(true);
  protected readonly template = signal('');
  protected readonly saved = signal(false);
  protected readonly saveProblem = signal<string | undefined>(undefined);
  protected readonly copies = signal<CopiesView | undefined>(undefined);
  /** Folder for copies as shown in the field. */
  protected readonly folder = signal('');
  protected readonly folderSaved = signal(false);
  protected readonly confirmAll = signal(false);
  /** Path of the Graphviz program as shown in the field. */
  protected readonly dot = signal('');
  protected readonly dotSaved = signal(false);
  protected readonly dotProblem = signal<string | undefined>(undefined);
  protected readonly folderProblem = signal<string | undefined>(undefined);
  /** Path of the program of the chosen development environment as shown in the field. */
  protected readonly program = signal('');
  protected readonly programSaved = signal(false);
  protected readonly programProblem = signal<string | undefined>(undefined);
  /** The file of the log of the server. */
  protected readonly logFile = signal<string | null>(null);

  constructor() {
    this.api.copies().then((copies) => this.copies.set(copies), () => this.copies.set(undefined));
    inject(Page).set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('settings'), link: ['/settings'] }], 'helpSettings');
    effect(() => {
      const settings = this.workspace.value();
      if (settings) {
        this.recording.set(settings.recording);
        this.quickRun.set(settings.quickRun);
        this.buildDependencies.set(settings.buildDependencies ?? true);
        this.template.set(settings.commitMessage ?? '');
        this.folder.set(settings.checkouts);
        this.dot.set(settings.graphvizDot ?? '');
        this.program.set((this.preferences.ide() === 'idea' ? settings.intellij : settings.vscode) ?? '');
      }
    });
    this.api.serverLog().then((log) => this.logFile.set(log.file), () => this.logFile.set(null));
  }

  protected save(current: WorkspaceSettings): void {
    this.saved.set(false);
    this.saveProblem.set(undefined);
    this.api.changeSettings({ recording: this.recording(), quickRun: this.quickRun(),
      commitMessage: this.template() || null, fingerprint: current.fingerprint,
      buildDependencies: current.buildDependencies === null ? null : this.buildDependencies() }).then(() => {
      this.saved.set(true);
      this.workspace.reload();
    }, (error: unknown) => {
      const problem = problemOf(error);
      this.saveProblem.set(problem.status === 409 ? this.i18n.t('conflict').replace('{time}', '') : problem.detail);
    });
  }

  /** Writes the folder for copies into the workspace file; empty for the default. */
  protected saveFolder(current: WorkspaceSettings, folder: string): void {
    this.folderSaved.set(false);
    this.folderProblem.set(undefined);
    this.api.changeSettings({ recording: current.recording, quickRun: current.quickRun,
      commitMessage: current.commitMessage, fingerprint: current.fingerprint, checkouts: folder.trim() }).then(() => {
      this.folderSaved.set(true);
      this.workspace.reload();
      this.api.copies().then((copies) => this.copies.set(copies), () => this.copies.set(undefined));
    }, (error: unknown) => {
      const problem = problemOf(error);
      this.folderProblem.set(problem.status === 409 ? this.i18n.t('conflict').replace('{time}', '') : problem.detail);
    });
  }

  protected reasonText(reason: string): string {
    const keys: Record<string, TextKey> = { NO_REPOSITORY: 'noRecordRepository', OPERATION_IN_PROGRESS:
      'noRecordOperation', NO_IDENTITY: 'noRecordIdentity' };
    return keys[reason] ? this.i18n.t(keys[reason]) : reason;
  }

  protected appearance(value: Appearance): void {
    this.preferences.setAppearance(value);
  }

  protected diagramLinks(value: DiagramLinks): void {
    this.preferences.setDiagramLinks(value);
  }

  protected ide(value: Ide): void {
    this.preferences.setIde(value);
    const settings = this.workspace.value();
    this.program.set((value === 'idea' ? settings?.intellij : settings?.vscode) ?? '');
    this.programSaved.set(false);
  }

  protected language(value: Language): void {
    this.i18n.use(value);
  }

  protected megabytes(bytes: number): string {
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  /** Writes the path of the Graphviz program into the settings of this computer; empty to look for it. */
  protected saveDot(current: WorkspaceSettings, dot: string): void {
    this.dotSaved.set(false);
    this.dotProblem.set(undefined);
    this.api.changeSettings({ recording: current.recording, quickRun: current.quickRun,
      commitMessage: current.commitMessage, fingerprint: current.fingerprint, graphvizDot: dot.trim() }).then(() => {
      this.dotSaved.set(true);
      this.workspace.reload();
    }, (error: unknown) => this.dotProblem.set(problemOf(error).detail));
  }

  /** Writes the path of the program of the chosen development environment; empty to look for it. */
  protected saveProgram(current: WorkspaceSettings, program: string): void {
    this.programSaved.set(false);
    this.programProblem.set(undefined);
    const field = this.preferences.ide() === 'idea' ? 'intellij' : 'vscode';
    this.api.changeSettings({ recording: current.recording, quickRun: current.quickRun,
      commitMessage: current.commitMessage, fingerprint: current.fingerprint, [field]: program.trim() }).then(() => {
      this.programSaved.set(true);
      this.workspace.reload();
    }, (error: unknown) => this.programProblem.set(problemOf(error).detail));
  }

  /** Removes every copy, also those of fixed states, after the question was confirmed. */
  protected clearAll(): void {
    this.confirmAll.set(false);
    this.api.clearCopies(true).then((copies) => this.copies.set(copies), () => undefined);
  }

  protected clearCopies(): void {
    this.api.clearCopies().then((copies) => this.copies.set(copies), () => undefined);
  }
}
