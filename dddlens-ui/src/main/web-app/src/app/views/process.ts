import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { ProcessElementRow, ProcessView } from '../core/api/types';
import { I18n } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { BpmnCanvas } from '../ui/bpmn-canvas';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';
import { SourceCode } from '../ui/source-code';
import { StepCalls } from '../ui/step-calls';

/**
 * The BPMN processes of an application: versions, deployment and how many of the steps handing work to code have a
 * performer.
 */
@Component({
  selector: 'dl-processes',
  imports: [ProblemNote, RefLink, RouterLink],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <section class="card scroll-x">
        <h1 class="title">{{ i18n.t('processes') }}</h1>
        @if (v.processes.length === 0) {
          <p class="sub">{{ i18n.t('noProcesses') }}</p>
        } @else {
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('processes') }}</th><th scope="col">{{ i18n.t('processVersions') }}</th>
              <th scope="col">{{ i18n.t('processDeployed') }}</th><th scope="col">{{ i18n.t('processBound') }}</th></tr></thead>
            <tbody>
              @for (row of v.processes; track row.ref.id) {
                <tr>
                  <td><a [routerLink]="['/app', app(), 'process', row.ref.id]">{{ row.ref.label }}</a>
                    <br><span class="mono sub">{{ row.ref.id }}</span></td>
                  <td>{{ row.versions }}</td>
                  <td>{{ row.deployed ? (row.deployedBy.join(', ') || '✓') : '–' }}</td>
                  <td [class.warn]="row.bound < row.steps">{{ row.bound }} / {{ row.steps }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
      @if (performers.value(); as p) {
        @if (p.open.length > 0) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processOpenPerformers') }}</h2>
            <ul>
              @for (open of p.open; track $index) {
                <li><dl-ref [ref]="open.type" /> <span class="mono">.{{ open.method }}()</span>
                  <span class="sub mono">{{ open.file }}@if (open.line > 0) {:{{ open.line }}}</span><br>
                  <span class="sub">{{ open.reason }}</span></li>
              }
            </ul>
            <p class="sub">{{ i18n.t('processOpenHelp') }}</p>
            <pre class="code proposal">{{ p.proposal.join('\n') }}</pre>
            <button type="button" class="btn small" (click)="copy(p.proposal)">{{ copied() ? i18n.t('copied') : i18n.t('copy') }}</button>
          </section>
        }
      }
      <section class="card">
        <h2>{{ i18n.t('processSourceAdd') }}</h2>
        <p class="sub">{{ i18n.t('processSourceHelp') }}</p>
        <div class="form">
          <label for="source-kind">{{ i18n.t('processSourceKind') }}</label>
          <select class="field" id="source-kind" [value]="kind()" (change)="kind.set($any($event.target).value)">
            <option value="path">{{ i18n.t('processSourcePath') }}</option>
            <option value="repository">{{ i18n.t('processSourceRepository') }}</option>
            <option value="artifact">{{ i18n.t('processSourceArtifact') }}</option>
          </select>
          @switch (kind()) {
            @case ('path') {
              <label for="source-path">{{ i18n.t('processSourcePath') }}</label>
              <input class="field" id="source-path" [value]="path()" (input)="path.set($any($event.target).value)"
                placeholder="../models/processes">
            }
            @case ('repository') {
              <label for="source-repository">{{ i18n.t('processSourceRepository') }}</label>
              <input class="field" id="source-repository" [value]="repository()"
                (input)="repository.set($any($event.target).value)" placeholder="https://git.example.com/models.git">
              <label for="source-commit">{{ i18n.t('processSourceCommit') }}</label>
              <input class="field" id="source-commit" [value]="commit()" (input)="commit.set($any($event.target).value)">
              <label for="source-directory">{{ i18n.t('processSourceDirectory') }}</label>
              <input class="field" id="source-directory" [value]="directory()"
                (input)="directory.set($any($event.target).value)">
            }
            @case ('artifact') {
              <label for="source-artifact">{{ i18n.t('processSourceArtifact') }}</label>
              <input class="field" id="source-artifact" [value]="artifact()"
                (input)="artifact.set($any($event.target).value)" placeholder="com.example:models:1.0.0">
            }
          }
          <button class="btn small primary" type="button" (click)="addSource()">{{ i18n.t('processSourceAdd') }}</button>
        </div>
        @if (added(); as sources) {
          <p class="sub" role="status">{{ i18n.t('processSourceSaved') }} {{ sources.join(', ') }}</p>
        }
        @if (failure(); as message) { <p class="error" role="alert">{{ message }}</p> }
      </section>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }
    .warn { color: var(--warn); }
    .proposal { white-space: pre; }
    .form { display: grid; grid-template-columns: max-content minmax(0, 32rem); gap: 6px 12px; align-items: center; }
    .form button { grid-column: 2; justify-self: start; }`,
})
export class ProcessesPage {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.app(), (app) => this.api.processes(app));
  protected readonly performers = load(() => this.app(), (app) => this.api.performers(app));
  protected readonly copied = signal(false);
  protected readonly kind = signal<'path' | 'repository' | 'artifact'>('path');
  protected readonly path = signal('');
  protected readonly repository = signal('');
  protected readonly commit = signal('');
  protected readonly directory = signal('');
  protected readonly artifact = signal('');
  protected readonly added = signal<string[] | undefined>(undefined);
  protected readonly failure = signal<string | undefined>(undefined);

  /** Copies the proposal for `processes.workers`. */
  protected copy(lines: string[]): void {
    void navigator.clipboard?.writeText(lines.join('\n')).then(() => this.copied.set(true));
  }

  /** Writes the source into the workspace file; the next full run reads it. */
  protected addSource(): void {
    this.failure.set(undefined);
    this.added.set(undefined);
    const kind = this.kind();
    this.api.addProcessSource({
      application: this.app(),
      path: kind === 'path' ? this.path() : null,
      repository: kind === 'repository' ? this.repository() : null,
      commit: kind === 'repository' ? this.commit() || null : null,
      directory: kind === 'repository' ? this.directory() || null : null,
      artifact: kind === 'artifact' ? this.artifact() : null,
    }).then((result) => this.added.set(result.sources), (error: unknown) => this.failure.set(problemOf(error).detail));
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.app(), link: ['/app', this.app()] },
      { label: this.i18n.t('processes'), link: ['/app', this.app(), 'processes'] }], 'helpProcesses', []));
  }
}

/**
 * One process: the drawing of the chosen version with the steps marked that hand work to code, its versions, the
 * elements with work type and performers, the participants and message flows, and the findings. A click on an
 * element in the drawing or in the table chooses it; the address carries it, so it can be linked to.
 */
@Component({
  selector: 'dl-process',
  imports: [ProblemNote, RefLink, RouterLink, BpmnCanvas, SourceCode, StepCalls],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.ref.label }} <span class="mono sub">{{ v.ref.id }}</span></h1>
          <p class="sub">
            @for (version of v.versions; track version.number) {
              <a [routerLink]="['/app', app(), 'process', key(v) + (version.number === 1 ? '' : '@' + version.number)]"
                [class.current]="version.number === v.version">{{ version.label }}</a>
              @if (version.leading) { ({{ i18n.t('processLeading') }}) }
              @if (version.deployed) { · {{ i18n.t('processDeployed') }} }
              @if (!$last) { <br> }
            }
          </p>
          @if (v.deployedBy.length > 0) {
            <p class="sub">{{ i18n.t('processDeployedBy') }}: {{ v.deployedBy.join(', ') }}</p>
          }
          @if (v.deliveries.length > 0) {
            <div class="scroll-x">
              <table class="t">
                <caption class="sub">{{ i18n.t('processDelivered') }}</caption>
                <thead><tr><th scope="col">{{ i18n.t('processDeliveryEnvironment') }}</th><th scope="col">{{ i18n.t('processDeliveryDefinition') }}</th>
                  <th scope="col">{{ i18n.t('processDeliveryChart') }}</th><th scope="col">{{ i18n.t('processDeliveryRelease') }}</th>
                  <th scope="col">{{ i18n.t('processDeliveryNamespace') }}</th></tr></thead>
                <tbody>
                  @for (delivery of v.deliveries; track delivery.chart.id + delivery.definition) {
                    <tr><td><dl-ref [ref]="delivery.environment" /></td><td>{{ delivery.definition }}</td>
                      <td><dl-ref [ref]="delivery.chart" /></td><td class="mono">{{ delivery.release }}</td>
                      <td class="mono">{{ delivery.namespace }}</td></tr>
                  }
                </tbody>
              </table>
            </div>
          }
          @if (v.differences.length > 0) {
            <details class="note"><summary>{{ i18n.t('processVersionDifferences') }} ({{ v.differences.length }})</summary>
              <ul class="differences">@for (difference of v.differences; track difference) { <li>{{ difference }}</li> }</ul>
            </details>
          }
          @if (!shownDeployed(v)) { <p class="note warn">{{ i18n.t('processNotDeployed') }}</p> }
          @for (finding of v.findings.slice(0, 3); track finding) { <p class="note warn">{{ finding }}</p> }
          @if (v.findings.length > 3) {
            <details class="note"><summary>{{ i18n.t('processMoreFindings') }} ({{ v.findings.length - 3 }})</summary>
              @for (finding of v.findings.slice(3); track finding) { <p class="note warn">{{ finding }}</p> }
            </details>
          }
          @if (!drawn(v)) {
            <p class="sub">{{ i18n.t('processNoLayout') }}</p>
          } @else if (model.value(); as m) {
            <dl-bpmn [xml]="m.text" [label]="v.ref.label" [selected]="element()" [bound]="bound(v)"
              [open]="open(v)" [finding]="finding(v)" [calls]="calls(v)" (chosen)="choose(v, $event)" />
          } @else if (model.problem()) {
            <p class="sub">{{ i18n.t('processNoDrawing') }}</p>
          }
        </section>
        @if (selectedRow(); as row) {
          <section class="card" aria-live="polite">
            <h2>{{ row.ref.label }} <span class="mono sub">{{ elementId(row) }}</span></h2>
            @if (row.needsCode && v.version === 1) {
              <p><a [routerLink]="['/app', app(), 'process', key(v), 'step', elementId(row)]">{{ i18n.t('processStepPage') }} →</a></p>
            }
            <p>{{ row.kind }}@if (row.event) { · {{ row.event }} }
              @if (row.line > 0) { · {{ i18n.t('line') }} {{ row.line }} }</p>
            @if (row.workType) { <p>{{ i18n.t('workTypes') }}: <span class="mono">{{ row.workType }}</span></p> }
            @for (companion of row.companions; track companion) { <p class="mono">{{ companion }}</p> }
            @for (performer of row.performers; track $index) {
              <p>{{ i18n.t('processPerformers') }}: <dl-ref [ref]="performer.type" />@if (performer.method) {
                <span class="mono">.{{ performer.method }}()</span> } ({{ performer.basis }})
                @if (performer.constant; as constant) { · {{ i18n.t('processConstant') }} <dl-ref [ref]="constant" /> }</p>
            }
            @if (row.needsCode && row.performers.length === 0) { <p class="warn">{{ i18n.t('processNoPerformer') }}</p> }
            @for (detail of row.details; track detail) { <p class="mono">{{ detail }}</p> }
            @if (row.called; as called) { <p>{{ i18n.t('processCalled') }}: <dl-ref [ref]="called" /></p> }
            <dl-step-calls [calls]="row.calls" />
            @if (row.code.length > 0) {
              <p>{{ i18n.t('processCode') }}: @for (type of row.code; track type.id) { <dl-ref [ref]="type" />@if (!$last) { , } }</p>
            }
            @if (excerpt(row); as lines) {
              <h3 class="h3">{{ i18n.t('processModelSource') }}</h3>
              <pre class="code" tabindex="0" [attr.aria-label]="i18n.t('processModelSource')"><code>@for (line of lines; track line.number) {<span class="line" [class.mark]="line.number === row.line"><span class="number" aria-hidden="true">{{ line.number }}</span>{{ line.text }}</span>}</code></pre>
            }
            @for (performer of row.performers; track $index) {
              @if (performer.application === app()) {
                <dl-source-code [app]="performer.application" [id]="performer.type.id"
                  [line]="performer.line > 0 ? performer.line : undefined" />
              }
            }
          </section>
        }
        <section class="card scroll-x">
          <h2>{{ i18n.t('processSteps') }}</h2>
          <table class="t steps">
            <thead><tr><th scope="col">{{ i18n.t('processSteps') }}</th><th scope="col">{{ i18n.t('processKind') }}</th>
              <th scope="col">{{ i18n.t('workTypes') }}</th><th scope="col">{{ i18n.t('processPerformers') }}</th>
              <th scope="col">{{ i18n.t('details') }}</th></tr></thead>
            <tbody>
              @for (row of v.elements; track row.ref.id) {
                <tr [class.current]="elementId(row) === element()">
                  <td><a [routerLink]="['/app', app(), 'process', key(v), 'element', elementId(row)]"
                    [queryParams]="version(v)">{{ row.ref.label }}</a><br><span class="mono sub">{{ elementId(row) }}</span></td>
                  <td>{{ row.kind }}@if (row.event) { <br><span class="sub">{{ row.event }}</span> }</td>
                  <td class="mono">{{ row.workType ?? '' }}@for (companion of row.companions; track companion) {
                    <br>{{ companion }} }</td>
                  <td>@for (performer of row.performers; track $index) {
                    <dl-ref [ref]="performer.type" />@if (performer.method) { <span class="mono">.{{ performer.method }}()</span> }<br>
                  } @empty { @if (row.needsCode) { <span class="warn">{{ i18n.t('processNoPerformer') }}</span> } }</td>
                  <td>@for (detail of row.details; track detail) { {{ detail }}<br> }
                    @if (row.called; as called) { {{ i18n.t('processCalled') }}: <dl-ref [ref]="called" /> }
                    <dl-step-calls [calls]="row.calls" /></td>
                </tr>
              }
            </tbody>
          </table>
        </section>
        @if (v.messages.length > 0) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processMessageList') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('processMessage') }}</th><th scope="col">{{ i18n.t('processSteps') }}</th>
                <th scope="col">{{ i18n.t('processSenders') }}</th><th scope="col">{{ i18n.t('processChannel') }}</th></tr></thead>
              <tbody>
                @for (message of v.messages; track message.name) {
                  <tr>
                    <td class="mono">{{ message.name }}</td>
                    <td>@for (ref of message.elements; track ref.id) { <dl-ref [ref]="ref" /><br> }</td>
                    <td>@for (ref of message.senders; track ref.id) { <dl-ref [ref]="ref" /><br> } @empty {
                      @if (message.external) { <span class="sub">{{ i18n.t('processFromOutside') }}</span> }
                      @else if (message.waits) { <span class="warn">{{ i18n.t('processNoSender') }}</span> } @else { – } }</td>
                    <td>@if (message.channel; as channel) { <dl-ref [ref]="channel" />
                        <span class="sub">({{ message.basis === 'configuration' ? i18n.t('processByConfiguration') : i18n.t('processByName') }})</span>
                      } @else {
                        @if (assigning() === message.name) {
                          <div class="assign">
                            <label [for]="'channel-' + $index">{{ i18n.t('processAssignChannel') }}</label>
                            <input class="field" [id]="'channel-' + $index" [value]="channel()" (input)="channel.set($any($event.target).value)">
                            <label [for]="'contract-' + $index">{{ i18n.t('processAssignContract') }}</label>
                            <input class="field" [id]="'contract-' + $index" [value]="contract()" (input)="contract.set($any($event.target).value)"
                              placeholder="orders.yaml#orders">
                            <button class="btn small primary" type="button" (click)="assign(message.name)">{{ i18n.t('processAssignSave') }}</button>
                          </div>
                        } @else {
                          <button class="btn small" type="button" (click)="startAssign(message.name)">{{ i18n.t('processAssign') }}</button>
                        }
                      }</td>
                  </tr>
                }
              </tbody>
            </table>
            @if (assigned(); as lines) { <p class="sub" role="status">{{ i18n.t('processAssigned') }} {{ lines.join(', ') }}</p> }
            @if (assignFailure(); as message) { <p class="error" role="alert">{{ message }}</p> }
          </section>
        }
        @if (v.errors.length > 0) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processErrorList') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('processError') }}</th><th scope="col">{{ i18n.t('processSteps') }}</th>
                <th scope="col">{{ i18n.t('processThrowers') }}</th></tr></thead>
              <tbody>
                @for (error of v.errors; track error.code) {
                  <tr><td class="mono">{{ error.code }}</td>
                    <td>@for (ref of error.elements; track ref.id) { <dl-ref [ref]="ref" /><br> }</td>
                    <td>@for (ref of error.throwers; track ref.id) { <dl-ref [ref]="ref" /><br> } @empty { – }</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
        @if (v.variables.length > 0) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processVariables') }}</h2>
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('processVariables') }}</th><th scope="col">{{ i18n.t('processReaders') }}</th>
                <th scope="col">{{ i18n.t('processWriters') }}</th></tr></thead>
              <tbody>
                @for (variable of v.variables; track variable.name) {
                  <tr><td class="mono">{{ variable.name }}</td>
                    <td>@for (ref of variable.readers; track ref.id) { <dl-ref [ref]="ref" /><br> } @empty { – }</td>
                    <td>@for (ref of variable.writers; track ref.kind + ref.id) { <dl-ref [ref]="ref" /><br> } @empty { – }</td></tr>
                }
              </tbody>
            </table>
          </section>
        }
        @if (v.participants.length > 0 || v.messageFlows.length > 0) {
          <section class="card scroll-x">
            <h2>{{ i18n.t('processParticipants') }}</h2>
            <ul>
              @for (participant of v.participants; track participant.id) {
                <li>{{ participant.name ?? participant.id }}
                  @if (participant.external) { ({{ i18n.t('processExternal') }}) }
                  @else if (participant.process) { → <span class="mono">{{ participant.process }}</span> }</li>
              }
            </ul>
            @if (v.messageFlows.length > 0) {
              <h3>{{ i18n.t('processMessageFlows') }}</h3>
              <ul>
                @for (flow of v.messageFlows; track $index) {
                  <li>{{ flow.from }} → {{ flow.to }}@if (flow.name) { : {{ flow.name }} }</li>
                }
              </ul>
            }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }
    .warn { color: var(--warn); }
    .note { margin: 4px 0; }
    .differences { margin: 4px 0 0; padding-left: 20px; }
    .steps td { overflow-wrap: break-word; }
    .current { font-weight: 600; }
    tr.current { background: var(--accent-soft); }
    .assign { display: grid; grid-template-columns: max-content minmax(0, 16rem); gap: 4px 8px; align-items: center; }
    .assign button { grid-column: 2; justify-self: start; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 12px 0 8px; font-weight: 600; }
    .line { display: block; white-space: pre; }
    .line.mark { background: var(--accent-soft); }
    .number { display: inline-block; min-width: 3.5em; padding-right: 1em; text-align: right; color: var(--muted); user-select: none; }`,
})
export class ProcessPage {
  readonly app = input.required<string>();
  /** Key of the process, optionally with `@number` of a version. */
  readonly id = input.required<string>();
  /** The chosen element, from the address. */
  readonly element = input<string | undefined>(undefined);
  /** Number of the version when an element is chosen, from the address. */
  readonly v = input<string | undefined>(undefined);
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly chosenId = computed(() => {
    const v = this.v();
    return v && !this.id().includes('@') && v !== '1' ? this.id() + '@' + v : this.id();
  });
  protected readonly view = load(() => [this.app(), this.chosenId()] as const,
    ([app, id]) => this.api.process(app, id));
  protected readonly model = load(() => [this.app(), this.chosenId()] as const,
    ([app, id]) => this.api.processModel(app, id));
  protected readonly assigning = signal<string | undefined>(undefined);
  protected readonly channel = signal('');
  protected readonly contract = signal('');
  protected readonly assigned = signal<string[] | undefined>(undefined);
  protected readonly assignFailure = signal<string | undefined>(undefined);
  protected readonly selectedRow = computed(() => {
    const element = this.element();
    return element ? this.view.value()?.elements.find((row) => this.idOf(row) === element) : undefined;
  });

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.app(), link: ['/app', this.app()] },
      { label: this.i18n.t('processes'), link: ['/app', this.app(), 'processes'] },
      { label: this.view.value()?.ref.label ?? this.id(), link: ['/app', this.app(), 'process', this.id()] }],
    'helpProcess', []));
  }

  /** The key of the process without version. */
  protected key(view: ProcessView): string {
    return view.ref.id;
  }

  /** The query parameter naming the shown version, if it is not the leading one. */
  protected version(view: ProcessView): Record<string, string> {
    return view.version === 1 ? {} : { v: String(view.version) };
  }

  /** The identifier of an element in the file. */
  protected elementId(row: ProcessElementRow): string {
    return this.idOf(row);
  }

  protected bound(view: ProcessView): string[] {
    return marks(view).bound;
  }

  protected open(view: ProcessView): string[] {
    return marks(view).open;
  }

  protected finding(view: ProcessView): string[] {
    return marks(view).finding;
  }

  protected calls(view: ProcessView): Record<string, string> {
    return calledSystems(view);
  }

  /** Whether an analysed application deploys the shown version. */
  /** Tells whether the shown version carries a drawing (BPMNDI); without one bpmn-js has nothing to show. */
  protected drawn(view: ProcessView): boolean {
    return view.versions.find((version) => version.number === view.version)?.layout !== false;
  }

  protected shownDeployed(view: ProcessView): boolean {
    return view.versions.find((version) => version.number === view.version)?.deployed ?? true;
  }

  /** Opens the form assigning a channel to a message. */
  protected startAssign(message: string): void {
    this.assigning.set(message);
    this.channel.set('');
    this.contract.set('');
    this.assignFailure.set(undefined);
  }

  /** Writes the assignment into the configuration of the application; the next run takes it. */
  protected assign(message: string): void {
    this.assignFailure.set(undefined);
    this.api.assignProcessMessage({ application: this.app(), message, channel: this.channel() || null,
      contract: this.contract() || null })
      .then((result) => { this.assigned.set(result.messages); this.assigning.set(undefined); },
        (error: unknown) => this.assignFailure.set(problemOf(error).detail));
  }

  /** Opens the page of a step clicked in the drawing; another element of the process is chosen on this page. */
  protected choose(view: ProcessView, element: string): void {
    const row = view.elements.find((candidate) => this.idOf(candidate) === element);
    if (row?.called) {
      // a call activity leads to the process it starts, also in another application
      void this.router.navigate(['/app', row.called.application ?? this.app(), 'process', row.called.id]);
    } else if (row?.needsCode && view.version === 1) {
      void this.router.navigate(['/app', this.app(), 'process', view.ref.id, 'step', element]);
    } else if (row) {
      void this.router.navigate(['/app', this.app(), 'process', view.ref.id, 'element', element],
        { queryParams: this.version(view) });
    }
  }

  /** The lines of the model around the start tag of an element, as the source view of a class shows them. */
  protected excerpt(row: ProcessElementRow): { number: number; text: string }[] | undefined {
    const text = this.model.value()?.text;
    return text && row.line > 0 ? excerptOf(text, row.line) : undefined;
  }

  private idOf(row: ProcessElementRow): string {
    return elementIdOf(row);
  }
}

/** The identifier of an element in the file, from `key#element`. */
export function elementIdOf(row: ProcessElementRow): string {
  const hash = row.ref.id.indexOf('#');
  return hash < 0 ? row.ref.id : row.ref.id.substring(hash + 1);
}

/** The lines around a line of a text: three before, ten after, numbered from 1. */
export function excerptOf(text: string, line: number): { number: number; text: string }[] {
  const lines = text.split(/\r?\n/);
  const first = Math.max(1, line - 3);
  const last = Math.min(lines.length, line + 10);
  const result: { number: number; text: string }[] = [];
  for (let number = first; number <= last; number++) {
    result.push({ number, text: lines[number - 1] });
  }
  return result;
}

/**
 * The systems the steps call, by element: what the drawing notes at each step, e.g. `→ inventory (StockApi)`.
 *
 * @param view the process
 * @returns the note per identifier of an element; elements without calls are missing
 */
export function calledSystems(view: ProcessView): Record<string, string> {
  const notes: Record<string, string> = {};
  for (const row of view.elements) {
    if (row.calls.length > 0) {
      notes[elementIdOf(row)] = '→ ' + row.calls.map((call) => call.label).join(', ');
    }
  }
  return notes;
}

/** The elements handing work to code, with a performer and without. */
export function marks(view: ProcessView): { bound: string[]; open: string[]; finding: string[] } {
  const work = view.elements.filter((row) => row.needsCode);
  const named = (row: ProcessElementRow) => view.findings.some((finding) => finding.includes(elementIdOf(row))
    || (row.ref.label !== elementIdOf(row) && finding.includes(row.ref.label)));
  return {
    bound: work.filter((row) => row.performers.length > 0).map(elementIdOf),
    open: work.filter((row) => row.performers.length === 0).map(elementIdOf),
    finding: view.elements.filter(named).map(elementIdOf),
  };
}
