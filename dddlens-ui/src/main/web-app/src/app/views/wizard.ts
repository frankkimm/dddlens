import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { BuildTest, WizardAnalysis, WizardDeployment, WizardFound, WizardFrontend, WizardInspection, WizardProject } from '../core/api/types';
import { I18n, TextKey } from '../core/i18n';
import { Page } from '../core/page';
import { Runs } from '../core/runs';
import { BrowseButton } from '../ui/browse-button';

type Step = 1 | 2 | 3 | 4;

const KINDS: Record<string, TextKey> = {
  MAVEN_BUILD: 'kindMavenBuild', SOURCES: 'kindSources', ARTIFACTS: 'kindArtifacts', CUSTOM_BUILD: 'kindCustomBuild',
  FETCH_SOURCES: 'kindFetchSources', FETCH_BUILD: 'kindFetchBuild',
};
const PROBLEMS: Record<string, TextKey> = {
  NOT_FOUND: 'wizNotFound', NOT_READABLE: 'wizNotReadable', INVALID_PATH: 'wizInvalidPath', UNREACHABLE: 'wizUnreachable',
  INVALID_NAME: 'wizInvalidName', NAME_TAKEN: 'wizNameTaken', KIND_NOT_POSSIBLE: 'wizKindNotPossible',
  BUILD_COMMAND_MISSING: 'wizBuildCommandMissing', STATE_MISSING: 'wizStateMissing', NOTHING_ANALYSED: 'wizNothingAnalysed',
  UNKNOWN_MODULE: 'wizUnknownModule', MODULE_TWICE: 'wizModuleTwice', CONFIG_PLACE: 'wizConfigPlace',
  NO_PROJECT: 'wizNoProject',
};

/** A project in the wizard: what was found and the values the user edits. */
interface Entry {
  found: WizardFound;
  project: WizardProject;
  skipped: boolean;
  test?: BuildTest;
  testing?: boolean;
  analysis?: WizardAnalysis;
  analysing?: boolean;
  profile?: string;
  /** Name under which the project is in the workspace file since it was saved. */
  savedName?: string;
}

/**
 * The wizard that builds a workspace in four steps (ui-konzept, section 6): sources, values per project, first
 * configuration per project, outputs. Every step leaves complete files only; project folders stay untouched unless the
 * user chooses to keep the configuration there.
 */
@Component({
  selector: 'dl-wizard',
  imports: [BrowseButton],
  template: `
    <div class="stack">
      <section class="card">
        <h1 class="title">{{ adding() ? i18n.t('addApplication') : i18n.t('newWorkspace') }}</h1>
        <ol class="steps" [attr.aria-label]="i18n.t('wizSteps')">
          @for (s of steps; track s.step) {
            <li [class.current]="step() === s.step" [class.done]="step() > s.step" [attr.aria-current]="step() === s.step ? 'step' : null">
              <span class="num">{{ s.step }}</span> {{ i18n.t(s.label) }}</li>
          }
        </ol>
      </section>

      @switch (step()) {
        @case (1) {
          <section class="card" aria-labelledby="sources-title">
            <h2 id="sources-title">{{ i18n.t('wizSources') }}</h2>
            <label for="wiz-doc" class="label">{{ i18n.t('wizDocumentation') }} *</label>
            <div class="with-browse">
              <input id="wiz-doc" class="field wide" [value]="documentation()" [disabled]="adding()"
                (input)="documentation.set($any($event.target).value)" placeholder="C:/work/architecture">
              <dl-browse-button kind="directory" [label]="i18n.t('wizDocumentation')" [start]="documentation()"
                [disabled]="adding()" (chosen)="documentation.set($event)" />
            </div>
            <p class="sub">{{ i18n.t('wizDocumentationNote') }}</p>
            <label for="wiz-locations" class="label">{{ i18n.t('wizLocations') }} *</label>
            <textarea id="wiz-locations" class="field wide" rows="4" [value]="locations()"
              (input)="locations.set($any($event.target).value)" placeholder="C:/work/order-service&#10;https://github.com/example/shop.git"></textarea>
            <dl-browse-button kind="directory" [label]="i18n.t('wizAddProjectFolder')" [start]="lastLocation()"
              (chosen)="addLocation($event)" />
            <p class="sub">{{ i18n.t('wizLocationsNote') }}</p>
            <div class="actions">
              <button class="btn" type="button" [disabled]="!documentation().trim() || !locations().trim() || busy()" (click)="inspect()">{{ i18n.t('wizInspect') }}</button>
            </div>
            @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
            @if (inspection(); as ins) {
              <p class="sub">{{ ins.existing ? i18n.t('wizExisting') : i18n.t('wizNewFile') }} <code>{{ ins.workspaceFile }}</code></p>
              @if (!ins.writable) { <p class="note error" role="alert">{{ i18n.t('wizNotWritable') }}</p> }
              <ul class="projects">
                @for (e of entries(); track e.found.location; let i = $index) {
                  <li class="project">
                    <div class="head"><code>{{ e.found.location }}</code>
                      <button class="btn small" type="button" (click)="remove(i)">{{ i18n.t('remove') }}</button></div>
                    @if (e.found.problem) {
                      <p class="note error">{{ problemText(e.found.problem) }}</p>
                    } @else {
                      <label [for]="'kind-' + i" class="label">{{ i18n.t('wizKind') }}</label>
                      <select [id]="'kind-' + i" class="field" [value]="e.project.kind" (change)="setKind(i, $any($event.target).value)">
                        @for (k of e.found.kinds; track k.kind) {
                          <option [value]="k.kind">{{ i18n.t(kindText(k.kind)) }} · {{ i18n.t(k.reliability === 'HIGH' ? 'reliabilityHigh' : 'reliabilityMedium') }}</option>
                        }
                      </select>
                      @if (kindOf(e).builds && e.found.remote) { <p class="note warn">{{ i18n.t('wizForeignBuild') }}</p> }
                    }
                  </li>
                }
              </ul>
              @if (!ins.repository) {
                <label class="check"><input type="checkbox" [checked]="createRepository()" (change)="createRepository.set(!createRepository())">
                  {{ i18n.t('wizCreateRepository') }}</label>
              }
            }
            <div class="actions">
              <button class="btn primary" type="button" [disabled]="usable().length === 0 || !inspection()?.writable" (click)="step.set(2)">{{ i18n.t('next') }}</button>
            </div>
          </section>
        }
        @case (2) {
          @if (correcting()) { <p class="note info">{{ i18n.t('wizCorrecting') }}</p> }
          @for (e of editable(); track e.found.location) {
            <section class="card project-card" [attr.aria-label]="e.project.name">
              <h2>{{ e.project.name || e.found.location }}</h2>
              <p class="sub"><code>{{ e.found.location }}</code> · {{ i18n.t(kindText(e.project.kind)) }}</p>
              <div class="form">
                <label [for]="'name-' + key(e)">{{ i18n.t('name') }} *</label>
                <input [id]="'name-' + key(e)" class="field" [value]="e.project.name" (input)="set(e, 'name', $any($event.target).value)">
                <label [for]="'version-' + key(e)">{{ e.found.remote ? i18n.t('wizRef') : i18n.t('version') }}@if (e.found.remote) { * }</label>
                <input [id]="'version-' + key(e)" class="field" [value]="e.project.version ?? ''" (input)="set(e, 'version', $any($event.target).value)">
                @if (kindOf(e).builds) {
                  <label [for]="'build-' + key(e)">{{ i18n.t('wizBuildCommand') }} *</label>
                  <span class="inline">
                    <input [id]="'build-' + key(e)" class="field wide mono" [value]="e.project.buildCommand ?? ''" (input)="set(e, 'buildCommand', $any($event.target).value)">
                    @if (!e.found.remote) {
                      <button class="btn small" type="button" [disabled]="e.testing" (click)="testBuild(e)">{{ i18n.t('wizTestCommand') }}</button>
                    }
                  </span>
                }
              </div>
              @if (e.testing) { <p class="sub" aria-busy="true">{{ i18n.t('wizTesting') }}</p> }
              @if (e.test; as t) {
                <div class="note" [class.ok]="t.success" [class.error]="!t.success" role="status">
                  {{ t.success ? i18n.t('wizTestOk') : i18n.t('wizTestFailed') }} ({{ t.seconds }} s)
                  @if (!t.success) { <pre class="mono tail">{{ t.tail.join('\n') }}</pre> }
                </div>
              }
              @if (e.found.modules.length > 0) {
                <fieldset class="modules">
                  <legend>{{ i18n.t('wizModules') }}</legend>
                  @for (m of e.found.modules; track m.coordinate) {
                    <div class="module">
                      <label [for]="'mod-' + key(e) + '-' + m.coordinate" class="mono">{{ m.coordinate }}</label>
                      <select [id]="'mod-' + key(e) + '-' + m.coordinate" class="field" [value]="moduleRole(e, m.coordinate)"
                        (change)="setModule(e, m.coordinate, $any($event.target).value)">
                        <option value="analyse">{{ i18n.t('wizAnalyse') }}</option>
                        <option value="classpath">{{ i18n.t('wizClasspathOnly') }}</option>
                        <option value="none">{{ i18n.t('wizLeaveOut') }}</option>
                      </select>
                    </div>
                  }
                </fieldset>
              }
              @if (e.found.configFile && !e.found.remote) {
                <fieldset class="modules">
                  <legend>{{ i18n.t('wizConfigPlace') }}</legend>
                  <label class="check"><input type="radio" [name]="'place-' + key(e)" [checked]="e.project.configPlace === 'PROJECT'"
                    (change)="set(e, 'configPlace', 'PROJECT')"> {{ i18n.t('wizConfigInProject') }} <code>{{ e.found.configFile }}</code></label>
                  <label class="check"><input type="radio" [name]="'place-' + key(e)" [checked]="e.project.configPlace === 'DOCUMENTATION'"
                    (change)="set(e, 'configPlace', 'DOCUMENTATION')"> {{ i18n.t('wizConfigInDocumentation') }}</label>
                </fieldset>
              }
              @for (p of problemsOf(e); track p.field + p.code) { <p class="note error" role="alert">{{ i18n.t(fieldText(p.field)) }}: {{ problemText(p.code) }}</p> }
            </section>
          }
          @for (f of frontends(); track f.entry.location) {
            <section class="card project-card" [attr.aria-label]="f.entry.name">
              <h2>{{ f.entry.name }} <span class="tag">{{ i18n.t('frontend') }}@if (f.entry.framework) { · {{ f.entry.framework }} }</span></h2>
              <p class="sub"><code>{{ f.entry.location }}</code></p>
              <label><input type="checkbox" [checked]="f.include" (change)="f.include = !f.include; refreshFrontends()"> {{ i18n.t('wizInclude') }}</label>
              @if (f.entry.apis.length > 0) {
                <p>{{ i18n.t('specifications') }}: @for (api of f.entry.apis; track api; let last = $last) { <code>{{ api }}</code>@if (!last) {, } }</p>
              }
              @for (p of f.entry.prefixes; track p.prefix) {
                <div class="actions">
                  <label [for]="'prefix-' + f.entry.name + p.prefix"><code>{{ p.prefix }}</code> → </label>
                  <select [id]="'prefix-' + f.entry.name + p.prefix" class="field" [value]="p.application ?? ''"
                    (change)="p.application = $any($event.target).value || null; refreshFrontends()">
                    <option value="">–</option>
                    @for (e of editable(); track e.found.location) { <option [value]="e.project.name">{{ e.project.name }}</option> }
                  </select>
                  @if (p.target) { <span class="sub mono">{{ p.target }}</span> }
                </div>
              }
            </section>
          }
          @for (d of deployments(); track d.entry.location) {
            <section class="card project-card" [attr.aria-label]="i18n.t('wizDeliveries') + ' ' + d.entry.repository">
              <h2>{{ i18n.t('wizDeliveries') }} <span class="tag">{{ d.entry.paths.length > 0 || d.entry.charts.length === 0 ? i18n.t('wizDeliveryDefinitions') : i18n.t('wizDeliveryCharts') }}</span></h2>
              <p class="sub"><code>{{ d.entry.repository }}</code> · {{ d.entry.ref }}</p>
              <label><input type="checkbox" [checked]="d.include" (change)="d.include = !d.include; refreshDeployments()"> {{ i18n.t('wizIncludeDeliveries') }}</label>
              @if (d.entry.paths.length > 0) {
                <p>{{ i18n.t('wizDeliveryPaths') }}: @for (path of d.entry.paths; track path; let last = $last) { <code>{{ path }}</code>@if (!last) {, } }</p>
              }
              @for (chart of d.entry.charts; track chart.path) {
                <p><code>{{ chart.path }}</code> → @for (environment of chart.environments; track environment.name; let last = $last) { {{ environment.name }}@if (!last) {, } }</p>
              }
            </section>
          }
          @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          <div class="actions">
            <button class="btn" type="button" (click)="back()">{{ i18n.t('back') }}</button>
            <button class="btn primary" type="button" [disabled]="busy()" (click)="save()">{{ i18n.t('wizSave') }}</button>
          </div>
        }
        @case (3) {
          @for (e of saved(); track e.project.name) {
            <section class="card" [attr.aria-label]="e.project.name">
              <h2>{{ e.project.name }} @if (e.skipped) { <span class="tag warn">{{ i18n.t('wizSkipped') }}</span> }</h2>
              @if (e.analysing) {
                <p class="sub" aria-busy="true">{{ i18n.t('wizAnalysing') }}</p>
              } @else if (e.analysis; as a) {
                @if (a.success) {
                  <p>{{ i18n.t('profile') }}: <b>{{ a.profile }}</b> · {{ a.scopeTypes }} {{ i18n.t('types') }} · {{ a.openTypes }} {{ i18n.t('wizOpen') }}</p>
                  <ul class="assessments">
                    @for (s of a.assessments; track s.profile) { <li>{{ s.profile }}: {{ (s.coverage * 100).toFixed(0) }} %</li> }
                  </ul>
                  <p class="sub">{{ i18n.t('wizConfigWritten') }} <code>{{ a.configFile }}</code></p>
                  <div class="actions">
                    <label [for]="'profile-' + e.project.name" class="visually-hidden">{{ i18n.t('profile') }}</label>
                    <select [id]="'profile-' + e.project.name" class="field" [value]="e.profile ?? a.profile ?? ''" (change)="e.profile = $any($event.target).value">
                      @for (s of a.assessments; track s.profile) { <option [value]="s.profile">{{ s.profile }}</option> }
                    </select>
                    <button class="btn small" type="button" (click)="analyse(e, e.profile ?? null)">{{ i18n.t('wizChangeProfile') }}</button>
                  </div>
                } @else {
                  <p class="note error" role="alert">{{ a.stage }}: {{ a.failure }}</p>
                  @if (a.tail.length > 0) { <pre class="mono tail">{{ a.tail.join('\n') }}</pre> }
                  <div class="actions">
                    <button class="btn small" type="button" (click)="analyse(e, null)">{{ i18n.t('retry') }}</button>
                    <button class="btn small" type="button" (click)="correct(e)">{{ i18n.t('wizCorrect') }}</button>
                    <button class="btn small" type="button" (click)="e.skipped = !e.skipped; refresh()">{{ e.skipped ? i18n.t('wizInclude') : i18n.t('wizSkip') }}</button>
                  </div>
                }
              }
            </section>
          }
          <div class="actions">
            <button class="btn primary" type="button" [disabled]="!analysed()" (click)="outputs()">{{ i18n.t('next') }}</button>
          </div>
        }
        @case (4) {
          <section class="card" aria-labelledby="outputs-title">
            <h2 id="outputs-title">{{ i18n.t('wizOutputs') }}</h2>
            @if (runs.full(); as r) {
              <ul class="steps-list" aria-live="polite">
                @for (a of r.applications; track a.application) {
                  <li><b>{{ a.application }}</b> · {{ a.step }} @if (a.result) { · {{ a.result }} }</li>
                }
              </ul>
              @if (!r.running) {
                @if (untouched()) { <p class="note ok">{{ i18n.t('wizUntouched') }}</p> }
                <button class="btn primary" type="button" (click)="finish()">{{ i18n.t('wizFinish') }}</button>
              }
            } @else {
              <p class="sub" aria-busy="true">{{ i18n.t('runRunning') }}</p>
            }
            @if (problem(); as p) { <p class="note error" role="alert">{{ p }}</p> }
          </section>
        }
      }
    </div>`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }
    .with-browse { display: flex; gap: 8px; align-items: center; }
    .with-browse .wide { flex: 1; min-width: 0; }
    .steps { display: flex; gap: 16px; list-style: none; padding: 0; margin: 0; flex-wrap: wrap; }
    .steps li { color: var(--muted); }
    .steps li.current { color: var(--fg); font-weight: 600; }
    .steps .num { display: inline-block; width: 22px; height: 22px; line-height: 22px; text-align: center; border-radius: 50%;
      border: 1px solid var(--line); margin-right: 4px; }
    .steps li.current .num { background: var(--accent); color: var(--on-accent); border-color: var(--accent); }
    .label { display: block; margin-top: 8px; }
    .wide { width: 100%; }
    .projects { list-style: none; padding: 0; display: flex; flex-direction: column; gap: 10px; }
    .project { border: 1px solid var(--line); border-radius: var(--radius-box); padding: 8px 12px; }
    .head { display: flex; justify-content: space-between; gap: 8px; align-items: center; overflow-wrap: anywhere; }
    .form { display: grid; grid-template-columns: max-content 1fr; gap: 8px 12px; align-items: center; }
    .inline { display: flex; gap: 8px; }
    .modules { border: 1px solid var(--line); border-radius: var(--radius-box); padding: 8px 12px; margin-top: 10px; }
    .module { display: flex; justify-content: space-between; gap: 8px; align-items: center; padding: 2px 0; }
    .check { display: flex; gap: 6px; align-items: center; margin-top: 8px; }
    .actions { display: flex; gap: 8px; margin-top: 10px; align-items: center; flex-wrap: wrap; }
    .tail { max-height: 200px; overflow: auto; white-space: pre-wrap; font-size: 12px; }
    @media (max-width: 640px) { .form { grid-template-columns: 1fr; } }`,
})
export class WizardPage {
  /** Adds a chosen project folder as a line of its own unless it is listed already. */
  protected addLocation(path: string): void {
    const lines = this.locations().split(/\r?\n/).map((line) => line.trim()).filter((line) => line);
    if (!lines.includes(path)) {
      this.locations.set([...lines, path].join('\n'));
    }
  }

  protected readonly i18n = inject(I18n);
  protected readonly runs = inject(Runs);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly steps: { step: Step; label: TextKey }[] = [
    { step: 1, label: 'wizSources' }, { step: 2, label: 'wizValues' }, { step: 3, label: 'wizConfiguration' },
    { step: 4, label: 'wizOutputs' },
  ];
  protected readonly step = signal<Step>(1);
  protected readonly adding = signal(false);
  protected readonly documentation = signal('');
  protected readonly locations = signal('');
  /** The last location typed or chosen, where the dialog for the next project folder starts. */
  protected readonly lastLocation = computed(() => this.locations().split(/\r?\n/).map((line) => line.trim())
    .filter((line) => line && !/^[a-z]+:\/\//i.test(line)).at(-1) ?? null);
  protected readonly createRepository = signal(false);
  protected readonly inspection = signal<WizardInspection | undefined>(undefined);
  protected readonly entries = signal<Entry[]>([]);
  /** The frontends found among the folders, with the choice to include them. */
  protected readonly frontends = signal<{ entry: WizardFrontend; include: boolean }[]>([]);
  /** The sources of deliveries found in the folders, with the choice to include them. */
  protected readonly deployments = signal<{ entry: WizardDeployment; include: boolean }[]>([]);
  protected readonly saved = signal<Entry[]>([]);
  protected readonly problems = signal<{ location: string; field: string; code: string }[]>([]);
  protected readonly problem = signal<string | undefined>(undefined);
  protected readonly busy = signal(false);
  /** Locations of saved projects the user corrects after a failure in step 3. */
  protected readonly correcting = signal<string[] | undefined>(undefined);

  protected readonly usable = computed(() => this.entries().filter((entry) => !entry.found.problem && entry.found.proposal));
  /** The projects of step 2: all usable ones, or while correcting only the corrected ones. */
  protected readonly editable = computed(() => {
    const correcting = this.correcting();
    return correcting ? this.entries().filter((entry) => correcting.includes(entry.found.location)) : this.usable();
  });
  protected readonly analysed = computed(() => this.saved().length > 0
    && this.saved().every((entry) => entry.skipped || entry.analysis?.success));
  protected readonly untouched = computed(() => this.saved().every((entry) => entry.project.configPlace !== 'PROJECT'));

  constructor() {
    inject(Page).set([{ label: 'dddlens', link: ['/'] }, { label: this.i18n.t('newWorkspace'), link: ['/wizard'] }],
      'helpWizard');
    effect(() => {
      // adding to the open workspace: its folder is the documentation folder
      const add = this.route.snapshot.queryParamMap.get('add') === '1';
      untracked(() => {
        if (add) {
          this.adding.set(true);
          this.api.status().then((status) => {
            if (status.file) {
              this.documentation.set(status.file.replace(/[\\/][^\\/]+$/, ''));
            }
          });
        }
      });
    });
  }

  /** Makes the changed choices of the sources of deliveries visible. */
  protected refreshDeployments(): void {
    this.deployments.update((deployments) => [...deployments]);
  }

  /** Makes the changed choices of the frontends visible. */
  protected refreshFrontends(): void {
    this.frontends.update((frontends) => [...frontends]);
  }

  protected inspect(): void {
    this.busy.set(true);
    this.problem.set(undefined);
    const locations = this.locations().split(/\r?\n/).map((line) => line.trim()).filter((line) => line.length > 0);
    this.api.inspectSources(this.documentation().trim(), locations).then((inspection) => {
      this.inspection.set(inspection);
      this.entries.set(inspection.projects.map((found) => ({ found, project: { ...(found.proposal ?? emptyProject(found)) },
        skipped: false })));
      this.frontends.set(inspection.projects.filter((found) => found.frontend).map((found) => ({
        entry: { ...found.frontend!, prefixes: found.frontend!.prefixes.map((prefix) => ({ ...prefix })) }, include: true })));
      this.deployments.set(inspection.projects.filter((found) => found.deployment).map((found) => ({
        entry: found.deployment!, include: true })));
      this.busy.set(false);
    }, (error: unknown) => {
      this.problem.set(problemOf(error).detail);
      this.busy.set(false);
    });
  }

  protected remove(index: number): void {
    this.entries.update((entries) => entries.filter((_, i) => i !== index));
  }

  protected setKind(index: number, kind: string): void {
    this.entries.update((entries) => entries.map((entry, i) => i !== index ? entry : {
      ...entry,
      project: { ...entry.project, kind: kind as WizardProject['kind'],
        buildCommand: entry.found.kinds.find((k) => k.kind === kind)?.builds
          ? entry.project.buildCommand ?? 'mvn -B -q install -DskipTests' : null },
    }));
  }

  protected kindOf(entry: Entry): { builds: boolean } {
    return entry.found.kinds.find((kind) => kind.kind === entry.project.kind) ?? { builds: false };
  }

  protected set(entry: Entry, field: keyof WizardProject, value: string): void {
    this.entries.update((entries) => entries.map((each) => each !== entry ? each
      : { ...each, project: { ...each.project, [field]: value === '' && field !== 'name' ? null : value } }));
  }

  protected moduleRole(entry: Entry, coordinate: string): string {
    return entry.project.analysed.includes(coordinate) ? 'analyse'
      : entry.project.classpath.includes(coordinate) ? 'classpath' : 'none';
  }

  protected setModule(entry: Entry, coordinate: string, role: string): void {
    const analysed = entry.project.analysed.filter((each) => each !== coordinate);
    const classpath = entry.project.classpath.filter((each) => each !== coordinate);
    if (role === 'analyse') {
      analysed.push(coordinate);
    } else if (role === 'classpath') {
      classpath.push(coordinate);
    }
    this.entries.update((entries) => entries.map((each) => each !== entry ? each
      : { ...each, project: { ...each.project, analysed, classpath } }));
  }

  protected testBuild(entry: Entry): void {
    this.patch(entry, { testing: true, test: undefined });
    this.api.testBuild(entry.found.location, entry.project.buildCommand ?? '').then(
      (test) => this.patch(entry, { testing: false, test }),
      (error: unknown) => {
        this.patch(entry, { testing: false });
        this.problem.set(problemOf(error).detail);
      });
  }

  protected save(): void {
    this.busy.set(true);
    this.problem.set(undefined);
    this.problems.set([]);
    const editing = this.editable();
    const correcting = this.correcting();
    const replace = correcting ? this.saved().filter((entry) => correcting.includes(entry.found.location))
      .map((entry) => entry.savedName ?? entry.project.name) : [];
    this.api.saveWorkspace(this.documentation().trim(), editing.map((entry) => entry.project),
      !correcting && this.createRepository(), replace, correcting ? [] : this.frontends()
        .filter((frontend) => frontend.include).map((frontend) => frontend.entry), correcting ? [] : this.deployments()
        .filter((deployment) => deployment.include).map((deployment) => deployment.entry))
      .then((saved) => {
        this.busy.set(false);
        if (saved.problems.length > 0) {
          this.problems.set(saved.problems);
          return;
        }
        const fresh = editing.map((entry) => ({ ...entry, savedName: entry.project.name, analysis: undefined, skipped: false }));
        this.saved.set(correcting ? this.saved().map((entry) => fresh.find((each) => each.found.location === entry.found.location) ?? entry)
          : fresh);
        this.correcting.set(undefined);
        this.step.set(3);
        void this.analyseAll(fresh.map((entry) => entry.found.location));
      }, (error: unknown) => {
        this.busy.set(false);
        this.problem.set(problemOf(error).detail);
      });
  }

  protected problemsOf(entry: Entry): { field: string; code: string }[] {
    return this.problems().filter((problem) => problem.location === entry.found.location);
  }

  protected async analyse(entry: Entry, profile: string | null): Promise<void> {
    entry.analysing = true;
    this.refresh();
    try {
      entry.analysis = await this.api.generateConfiguration(entry.project.name, profile);
    } catch (error: unknown) {
      entry.analysis = { application: entry.project.name, success: false, stage: 'ANALYSIS',
        failure: problemOf(error).detail, tail: [], profile: null, forced: false, assessments: [], scopeTypes: 0,
        openTypes: 0, configFile: '', report: null };
    }
    entry.analysing = false;
    this.refresh();
  }

  protected refresh(): void {
    this.saved.update((entries) => [...entries]);
  }

  protected outputs(): void {
    const applications = this.saved().filter((entry) => !entry.skipped).map((entry) => entry.project.name);
    this.step.set(4);
    this.api.startRun(applications, false, null).then((run) => this.runs.follow(run),
      (error: unknown) => this.problem.set(problemOf(error).detail));
  }

  protected finish(): void {
    void this.router.navigate(['/system']);
  }

  protected kindText(kind: string): TextKey {
    return KINDS[kind] ?? 'kindSources';
  }

  protected problemText(code: string): string {
    return PROBLEMS[code] ? this.i18n.t(PROBLEMS[code]) : code;
  }

  protected fieldText(field: string): TextKey {
    const fields: Record<string, TextKey> = { name: 'name', version: 'version', buildCommand: 'wizBuildCommand',
      analysed: 'wizModules', classpath: 'wizModules', kind: 'wizKind', configPlace: 'wizConfigPlace', projects: 'wizLocations' };
    return fields[field] ?? 'name';
  }

  protected key(entry: Entry): string {
    return String(this.entries().indexOf(entry));
  }

  /** Goes back to step 3 to correct a saved project: its values in step 2, saved again in place of its entry. */
  protected correct(entry: Entry): void {
    this.correcting.set([entry.found.location]);
    this.entries.update((entries) => entries.map((each) => each.found.location === entry.found.location
      ? { ...each, project: { ...entry.project } } : each));
    this.step.set(2);
  }

  protected back(): void {
    if (this.correcting()) {
      this.correcting.set(undefined);
      this.step.set(3);
    } else {
      this.step.set(1);
    }
  }

  private async analyseAll(locations: string[]): Promise<void> {
    for (const entry of this.saved().filter((each) => locations.includes(each.found.location))) {
      await this.analyse(entry, null);
    }
  }

  private patch(entry: Entry, change: Partial<Entry>): void {
    this.entries.update((entries) => entries.map((each) => each === entry || each.found.location === entry.found.location
      ? { ...each, ...change } : each));
  }
}

function emptyProject(found: WizardFound): WizardProject {
  return { location: found.location, kind: 'SOURCES', name: '', version: null, buildCommand: null, analysed: [], classpath: [],
    configPlace: 'DOCUMENTATION', configFile: null };
}
