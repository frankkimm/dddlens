import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { ViewState } from '../view-state';
import { viewInStates } from './view-in-states';
import { Observable, firstValueFrom, map, shareReplay, switchMap } from 'rxjs';
import type {
  AccessOptions, AccessRequest, AnalysisView, ApplicationView, BuildTest, CodeChanges, CodeComparison, CodeDiff,
  ApplicationFileContent, ApplicationFilesView, CodeStateCheck, CodeStates,
  ComparisonView, ConfigurationView, CopiesView, EffectiveConfigurationView, CorrectionRequest, CorrectionResult, FixOptions, FullRun, IdeOpened, ServerLogView,
  ChannelDeclarationResult, ChannelsView, ChartDependencies,
  ProcessSourceRequest, ProcessSourceResult, ProcessesView, ProcessModelView,
  ProcessStepView, PerformersView, ProcessMessageRequest, ProcessMessageResult, ProcessMapView, ProcessView,
  ContractChannelView, ContractChannelsView, DeploymentIconsView, DeploymentAssignmentResult, DeploymentResourceView,
  DeploymentSourceView, DeploymentTreeView, PropertiesView, ReachabilityView, MeshView, EnvironmentComparisonView,
  DeploymentView, FrontendElementView, FrontendView, HistoryView, InterfaceView, OperationView, PartView,
  SpecificationView, RouteView, PendingChanges, Problem, ReachView, RecordResult, RuleChangeResult,
  RuleRequest, SearchView, SettingsView, MachineView, Source, StatusView, SystemView, TypeView, TypesView, UseCaseView,
  WizardAnalysis, WizardDeployment, WizardFrontend, WizardInspection, WizardProject, WizardSaved,
} from './types';

/** Filters of the list of types; empty values let everything pass. */
export interface TypeFilter {
  q?: string;
  role?: string;
  source?: string;
  layer?: string;
  part?: string;
  noRole?: boolean;
}

/** Calls the interface of the local server; every method maps to one operation of the contract. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly states = inject(ViewState);

  private readonly session$: Observable<string> = this.http.get<{ key: string }>('api/session').pipe(
    map((session) => session.key),
    shareReplay(1),
  );

  status(): Promise<StatusView> {
    return this.get<StatusView>('api/query/status');
  }

  system(): Promise<SystemView> {
    return this.view<SystemView>('api/query/system');
  }

  application(app: string): Promise<ApplicationView> {
    return this.view<ApplicationView>(`api/query/apps/${enc(app)}`);
  }

  types(app: string, filter: TypeFilter): Promise<TypesView> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filter)) {
      if (value !== undefined && value !== null && value !== '' && value !== false) {
        params = params.set(key, String(value));
      }
    }
    return this.view<TypesView>(`api/query/apps/${enc(app)}/types`, params);
  }

  type(app: string, id: string): Promise<TypeView> {
    return this.view<TypeView>(`api/query/apps/${enc(app)}/types/${enc(id)}`);
  }

  source(app: string, id: string): Promise<Source> {
    return this.get<Source>(`api/query/apps/${enc(app)}/types/${enc(id)}/source`);
  }

  part(app: string, id: string): Promise<PartView> {
    return this.view<PartView>(`api/query/apps/${enc(app)}/parts/${enc(id)}`);
  }

  useCase(app: string, id: string): Promise<UseCaseView> {
    return this.view<UseCaseView>(`api/query/apps/${enc(app)}/use-cases/${enc(id)}`);
  }

  frontend(name: string): Promise<FrontendView> {
    return this.view<FrontendView>(`api/query/frontends/${enc(name)}`);
  }

  /** A route; its path keeps its slashes, the empty one is sent as `-`. */
  route(frontend: string, id: string): Promise<RouteView> {
    return this.view<RouteView>(`api/query/frontends/${enc(frontend)}/routes/${segments(id)}`);
  }

  /** A component or service of a frontend. */
  frontendElement(frontend: string, id: string): Promise<FrontendElementView> {
    return this.view<FrontendElementView>(`api/query/frontends/${enc(frontend)}/elements/${enc(id)}`);
  }

  /** Sets which application serves a prefix of a frontend; without application the prefix goes. */
  setPrefix(frontend: string, prefix: string, application: string | null, rewrite: string | null): Promise<unknown> {
    return this.post<unknown>(`api/command/frontends/${enc(frontend)}/prefixes`, { prefix, application, rewrite });
  }

  operation(id: string): Promise<OperationView> {
    return this.view<OperationView>(`api/query/operations/${segments(id)}`);
  }

  specification(id: string): Promise<SpecificationView> {
    return this.view<SpecificationView>(`api/query/specifications/${segments(id)}`);
  }

  /**
   * The environment matrix with the definitions, the catalogue and the findings about deliveries.
   *
   * @param beside loaded beside the view on screen, e.g. for the navigation, without changing its mark
   */
  deployment(beside = false): Promise<DeploymentView> {
    return this.view<DeploymentView>('api/query/deployment', new HttpParams(), beside);
  }

  /** The icons of the kinds of resources, loaded beside the view on screen. */
  deploymentIcons(): Promise<DeploymentIconsView> {
    return this.view<DeploymentIconsView>('api/query/deployment/icons', new HttpParams(), true);
  }

  /** The tree of resources of an application in an environment. */
  deploymentTree(environment: string, app: string): Promise<DeploymentTreeView> {
    return this.view<DeploymentTreeView>(`api/query/deployment/${enc(environment)}/${enc(app)}`);
  }

  /** One resource of the tree of an application in an environment. */
  deploymentResource(environment: string, app: string, namespace: string, kind: string,
    name: string): Promise<DeploymentResourceView> {
    return this.view<DeploymentResourceView>(
      `api/query/deployment/${enc(environment)}/${enc(app)}/resources/${enc(namespace)}/${enc(kind)}/${enc(name)}`);
  }

  /**
   * The values of the properties of an application per environment it is delivered to.
   *
   * @param beside loaded beside the view on screen, without changing its mark
   */
  properties(app: string, beside = false): Promise<PropertiesView> {
    return this.view<PropertiesView>(`api/query/apps/${enc(app)}/properties`, new HttpParams(), beside);
  }

  /** The differences of what is delivered of an application in two environments. */
  environmentComparison(app: string, from: string, to: string): Promise<EnvironmentComparisonView> {
    return this.view<EnvironmentComparisonView>(`api/query/deployment/compare/${enc(app)}`,
      new HttpParams().set('from', from).set('to', to));
  }

  /**
   * The rules of network and mesh at the connections of the system per environment.
   *
   * @param beside loaded beside the view on screen, without changing its mark
   */
  mesh(beside = false): Promise<MeshView> {
    return this.view<MeshView>('api/query/deployment/mesh', new HttpParams(), beside);
  }

  /** The paths from outside to the operations of one application. */
  reachability(app: string): Promise<ReachabilityView> {
    return this.view<ReachabilityView>(`api/query/apps/${enc(app)}/reachability`);
  }

  /**
   * The paths from outside to the operations of all applications.
   *
   * @param beside loaded beside the view on screen, without changing its mark
   */
  allReachability(beside = false): Promise<ReachabilityView> {
    return this.view<ReachabilityView>('api/query/deployment/reachability', new HttpParams(), beside);
  }

  /** A file of a copy of a repository fetched for the deliveries. */
  deploymentSource(repository: string, ref: string | null, path: string): Promise<DeploymentSourceView> {
    let params = new HttpParams().set('repository', repository).set('path', path);
    if (ref) {
      params = params.set('ref', ref);
    }
    return this.view<DeploymentSourceView>('api/query/deployment/sources', params);
  }

  /** Opens a file of a copy of the deliveries in a development environment, at a line. */
  openDeploymentSource(repository: string, ref: string | null, path: string, line: number,
    ide: 'idea' | 'vscode'): Promise<IdeOpened> {
    return this.post<IdeOpened>('api/command/deployment/sources/open', { ide, repository, ref, path, line });
  }

  /** Names images and charts of an application in the workspace file so that its deliveries are assigned to it. */
  fetchChartDependencies(repository: string, ref: string | null, path: string): Promise<ChartDependencies> {
    return this.post<ChartDependencies>('api/command/deployment/charts/dependencies', { repository, ref, path });
  }

  assignDeployment(application: string, images: string[], charts: string[]): Promise<DeploymentAssignmentResult> {
    return this.post<DeploymentAssignmentResult>('api/command/workspace/deployment-assignments',
      { application, images, charts });
  }

  /** The contract channels of the workspace with their senders and receivers. */
  contractChannels(): Promise<ContractChannelsView> {
    return this.view<ContractChannelsView>('api/query/system/contract-channels');
  }

  /** One contract channel, by its key `specification#channel`. */
  contractChannel(key: string): Promise<ContractChannelView> {
    return this.view<ContractChannelView>(`api/query/system/contract-channels/${enc(key)}`);
  }

  /** The message channels of an application with their contract channel. */
  channels(app: string): Promise<ChannelsView> {
    return this.view<ChannelsView>(`api/query/apps/${enc(app)}/channels`);
  }

  /** The BPMN processes of an application. */
  processes(app: string): Promise<ProcessesView> {
    return this.view<ProcessesView>(`api/query/apps/${enc(app)}/processes`);
  }

  /** One process, by its key, optionally with `@number` of a version. */
  process(app: string, id: string): Promise<ProcessView> {
    return this.view<ProcessView>(`api/query/apps/${enc(app)}/processes/${enc(id)}`);
  }

  /** The BPMN text of a version of a process, loaded beside the view on screen. */
  processModel(app: string, id: string): Promise<ProcessModelView> {
    return this.view<ProcessModelView>(`api/query/apps/${enc(app)}/processes/${enc(id)}/model`, new HttpParams(),
      true);
  }

  /** One step of a process with the chains of its performers into the use cases. */
  processStep(app: string, id: string, element: string): Promise<ProcessStepView> {
    return this.view<ProcessStepView>(`api/query/apps/${enc(app)}/processes/${enc(id)}/steps/${enc(element)}`);
  }

  /**
   * The process map of the system.
   *
   * @param beside loaded beside the view on screen, e.g. for the navigation, without changing its mark
   */
  processMap(beside = false): Promise<ProcessMapView> {
    return this.view<ProcessMapView>('api/query/system/processes', new HttpParams(), beside);
  }

  /**
   * The performers of an application, the open ones and a proposal for `processes.workers`; loaded beside the view
   * on screen.
   */
  performers(app: string): Promise<PerformersView> {
    return this.view<PerformersView>(`api/query/apps/${enc(app)}/performers`, new HttpParams(), true);
  }

  /** Assigns a message of a process to a channel in the configuration of the application. */
  assignProcessMessage(request: ProcessMessageRequest): Promise<ProcessMessageResult> {
    return this.post<ProcessMessageResult>('api/command/workspace/process-messages', request);
  }

  /** Adds a further source of process models to an application in the workspace file. */
  addProcessSource(request: ProcessSourceRequest): Promise<ProcessSourceResult> {
    return this.post<ProcessSourceResult>('api/command/workspace/processes', request);
  }

  /** Assigns a channel of the code to a contract channel in the workspace file. */
  assignChannel(application: string, key: string, contract: string): Promise<ChannelDeclarationResult> {
    return this.post<ChannelDeclarationResult>('api/command/workspace/channel-assignments', { application, key, contract });
  }

  /** Declares that an external system sends to or receives from a contract channel. */
  declareExternalChannel(system: string, sends: boolean, contract: string, subscription: string | null): Promise<ChannelDeclarationResult> {
    const body = { contract, subscription };
    if (sends) {
      return this.post<ChannelDeclarationResult>(`api/command/workspace/external-systems/${enc(system)}/sends`, body);
    }
    return this.post<ChannelDeclarationResult>(`api/command/workspace/external-systems/${enc(system)}/receives`, body);
  }

  anInterface(app: string, id: string): Promise<InterfaceView> {
    return this.view<InterfaceView>(`api/query/apps/${enc(app)}/interfaces/${enc(id)}`);
  }

  reach(kind: 'table' | 'external' | 'channel', id: string): Promise<ReachView> {
    return this.view<ReachView>(`api/query/reach/${kind}/${enc(id)}`);
  }

  search(q: string, all = false): Promise<SearchView> {
    return firstValueFrom(this.http.get<SearchView>('api/query/search', { params: all ? { q, all: 'true' } : { q } }));
  }

  openWorkspace(path: string): Promise<StatusView> {
    return firstValueFrom(this.session$.pipe(switchMap((key) => this.http.post<StatusView>(
      'api/command/workspace/open', { path }, { headers: { 'X-Dddlens-Key': key } }))));
  }

  fixOptions(app: string, id: string): Promise<FixOptions> {
    return this.get<FixOptions>(`api/query/apps/${enc(app)}/types/${enc(id)}/fix`);
  }

  previewCorrection(app: string, request: CorrectionRequest): Promise<CorrectionResult> {
    return this.post<CorrectionResult>(`api/query/apps/${enc(app)}/corrections/preview`, request);
  }

  correct(app: string, request: CorrectionRequest): Promise<CorrectionResult> {
    return this.post<CorrectionResult>(`api/command/apps/${enc(app)}/corrections`, request);
  }

  accessOptions(app: string, useCase: string, table: string): Promise<AccessOptions> {
    return this.get<AccessOptions>(`api/query/apps/${enc(app)}/use-cases/${enc(useCase)}/access?table=${enc(table)}`);
  }

  previewAccess(app: string, request: AccessRequest): Promise<CorrectionResult> {
    return this.post<CorrectionResult>(`api/query/apps/${enc(app)}/access/preview`, request);
  }

  setAccess(app: string, request: AccessRequest): Promise<CorrectionResult> {
    return this.post<CorrectionResult>(`api/command/apps/${enc(app)}/access`, request);
  }

  quickRun(app: string): Promise<unknown> {
    return this.post<unknown>(`api/command/apps/${enc(app)}/quick-run`, {});
  }

  configuration(app: string): Promise<ConfigurationView> {
    return this.get<ConfigurationView>(`api/query/apps/${enc(app)}/configuration`);
  }

  /** What holds in a run of the application besides its file: conventions, added and covered entries. */
  effectiveConfiguration(app: string): Promise<EffectiveConfigurationView> {
    return this.get<EffectiveConfigurationView>(`api/query/apps/${enc(app)}/configuration/effective`);
  }

  previewRules(app: string, request: RuleRequest): Promise<RuleChangeResult> {
    return this.post<RuleChangeResult>(`api/query/apps/${enc(app)}/rules/preview`, request);
  }

  changeRules(app: string, request: RuleRequest): Promise<RuleChangeResult> {
    return this.post<RuleChangeResult>(`api/command/apps/${enc(app)}/rules`, request);
  }

  openInIde(app: string, id: string, ide: 'idea' | 'vscode'): Promise<IdeOpened> {
    return this.post<IdeOpened>(`api/command/apps/${enc(app)}/types/${enc(id)}/open`, { ide });
  }

  serverLog(): Promise<ServerLogView> {
    return firstValueFrom(this.http.get<ServerLogView>('api/query/log'));
  }

  currentRun(): Promise<FullRun | null> {
    return firstValueFrom(this.http.get<FullRun | null>('api/query/runs/current'));
  }

  startRun(applications: string[], record: boolean, message: string | null, build = true,
    source: 'classes' | 'sources' | null = null, current = false, images = true): Promise<FullRun> {
    return this.post<FullRun>('api/command/runs', { applications, record, message, build, source, current, images });
  }

  startCodeComparison(application: string, from: string, to: string | null, build: boolean,
    source: 'classes' | 'sources' | null): Promise<CodeComparison> {
    return this.post<CodeComparison>('api/command/code-comparisons', { application, from, to, build, source });
  }

  currentCodeComparison(): Promise<CodeComparison | undefined> {
    return firstValueFrom(this.http.get<CodeComparison | null>('api/query/code-comparisons/current'))
      .then((comparison) => comparison ?? undefined);
  }

  codeStates(application: string): Promise<CodeStates> {
    return firstValueFrom(this.http.get<CodeStates>(`api/query/apps/${encodeURIComponent(application)}/code-states`));
  }

  checkCodeState(application: string, state: string): Promise<CodeStateCheck> {
    return firstValueFrom(this.http.get<CodeStateCheck>(
      `api/query/apps/${encodeURIComponent(application)}/code-states/check`, { params: { state } }));
  }

  /** Whether the server can open the dialog of the operating system; asked once. */
  pathDialogAvailable(): Promise<boolean> {
    this.pathDialog ??= firstValueFrom(this.http.get<{ available: boolean }>('api/query/path-dialog'))
      .then((answer) => answer.available, () => false);
    return this.pathDialog;
  }

  /** Opens the dialog of the operating system and waits until it closes; null if cancelled. */
  choosePath(kind: 'directory' | 'yaml' | 'program', title: string, start: string | null): Promise<string | null> {
    return this.post<{ path: string | null }>('api/command/path-dialog', { kind, title, start })
      .then((answer) => answer.path);
  }

  applicationFiles(application: string): Promise<ApplicationFilesView> {
    return firstValueFrom(this.http.get<ApplicationFilesView>(
      `api/query/apps/${encodeURIComponent(application)}/files`));
  }

  applicationFile(application: string, name: string): Promise<ApplicationFileContent> {
    return firstValueFrom(this.http.get<ApplicationFileContent>(
      `api/query/apps/${encodeURIComponent(application)}/files/${encodeURIComponent(name)}`));
  }

  copies(): Promise<CopiesView> {
    return firstValueFrom(this.http.get<CopiesView>('api/query/copies'));
  }

  clearCopies(all = false): Promise<CopiesView> {
    return this.post<CopiesView>('api/command/copies/clear', { all });
  }

  cancelRun(id: string): Promise<unknown> {
    return this.post<unknown>(`api/command/runs/${enc(id)}/cancel`, {});
  }

  recordState(applications: string[], message: string | null): Promise<RecordResult> {
    return this.post<RecordResult>('api/command/record', { applications, record: true, message });
  }

  settings(): Promise<SettingsView> {
    return this.get<SettingsView>('api/query/settings');
  }

  changeSettings(settings: { recording: boolean; quickRun: boolean; commitMessage: string | null; checkouts?: string | null;
    graphvizDot?: string | null; buildDependencies?: boolean | null;
    fingerprint: string }): Promise<SettingsView> {
    return this.post<SettingsView>('api/command/settings', settings);
  }

  /** The central folder of dddlens on this computer with its caches and start scripts. */
  machine(): Promise<MachineView> {
    return this.get<MachineView>('api/query/machine');
  }

  /** Keeps another local Maven repository or central folder; empty for the default, null leaves it. */
  changeMachine(change: { mavenRepository?: string | null; home?: string | null }): Promise<MachineView> {
    return this.post<MachineView>('api/command/machine', change);
  }

  /** Empties the caches in the central folder. */
  clearMachineCache(): Promise<MachineView> {
    return this.post<MachineView>('api/command/machine/cache/clear', {});
  }

  /** Writes the start scripts of the running program into bin/ of the central folder. */
  installStartScripts(): Promise<MachineView> {
    return this.post<MachineView>('api/command/machine/scripts', {});
  }

  pendingChanges(app: string): Promise<PendingChanges> {
    return this.get<PendingChanges>(`api/query/apps/${enc(app)}/changes`);
  }

  discardChanges(app: string, fingerprint: string): Promise<PendingChanges> {
    return this.post<PendingChanges>(`api/command/apps/${enc(app)}/changes/discard`, { fingerprint });
  }

  commitChanges(app: string, fingerprint: string, message: string | null): Promise<RecordResult> {
    return this.post<RecordResult>(`api/command/apps/${enc(app)}/changes/commit`, { fingerprint, message });
  }

  analysis(app: string): Promise<AnalysisView> {
    return this.get<AnalysisView>(`api/query/apps/${enc(app)}/analysis`);
  }

  startAnalysis(app: string): Promise<AnalysisView> {
    return this.post<AnalysisView>(`api/command/apps/${enc(app)}/analysis`, {});
  }

  history(app: string | undefined, skip: number, limit: number): Promise<HistoryView> {
    const params = new HttpParams().set('skip', skip).set('limit', limit);
    return firstValueFrom(this.http.get<HistoryView>(app ? `api/query/apps/${enc(app)}/history` : 'api/query/history',
      { params }));
  }

  codeChanges(app: string | undefined, from: string, to: string): Promise<CodeChanges> {
    let params = new HttpParams().set('from', from).set('to', to);
    if (app) {
      params = params.set('app', app);
    }
    return firstValueFrom(this.http.get<CodeChanges>('api/query/code-changes', { params }));
  }

  codeDiff(app: string, from: string, to: string, path: string): Promise<CodeDiff> {
    return firstValueFrom(this.http.get<CodeDiff>('api/query/code-changes/file',
      { params: { app, from, to, path } }));
  }

  compare(from: string, to: string): Promise<ComparisonView> {
    return firstValueFrom(this.http.get<ComparisonView>('api/query/compare', { params: { from, to } }));
  }

  inspectSources(documentation: string, locations: string[]): Promise<WizardInspection> {
    return this.post<WizardInspection>('api/query/wizard/inspect', { documentation, locations });
  }

  testBuild(directory: string, command: string): Promise<BuildTest> {
    return this.post<BuildTest>('api/command/wizard/build-test', { directory, command });
  }

  saveWorkspace(documentation: string, projects: WizardProject[], createRepository: boolean,
    replace: string[] = [], frontends: WizardFrontend[] = [],
    deployments: WizardDeployment[] = []): Promise<WizardSaved> {
    return this.post<WizardSaved>('api/command/wizard/save', { documentation, projects, createRepository, replace,
      frontends, deployments });
  }

  generateConfiguration(app: string, profile: string | null): Promise<WizardAnalysis> {
    return this.post<WizardAnalysis>(`api/command/wizard/apps/${enc(app)}/configuration`, { profile });
  }

  /**
   * Link to a file of the last full run, by its path relative to the folder of the workspace. A browser drops `..`
   * from an address, so an output folder outside the workspace folder is reached with `@up` instead.
   */
  fileUrl(path: string): string {
    return 'api/files/' + path.split('/').map((segment) => (segment === '..' ? '@up' : enc(segment))).join('/');
  }

  private pathDialog: Promise<boolean> | undefined;

  private post<T>(url: string, body: unknown): Promise<T> {
    return firstValueFrom(this.session$.pipe(switchMap((key) => this.http.post<T>(url, body,
      { headers: { 'X-Dddlens-Key': key } }))));
  }

  /**
   * Loads a view; during a comparison in the newer state, and an element missing there in the older state, which
   * the frame then marks as removed. A view loaded beside the one on screen leaves that mark as it is.
   */
  private view<T>(url: string, params = new HttpParams(), beside = false): Promise<T> {
    return viewInStates((state) => firstValueFrom(this.http.get<T>(url,
      { params: state ? params.set('state', state) : params })), this.states.from(), this.states.to(),
    beside ? undefined : (removed) => this.states.removed.set(removed));
  }

  private get<T>(url: string): Promise<T> {
    return firstValueFrom(this.http.get<T>(url));
  }
}

/** An identifier that may hold slashes: each part encoded, the slashes kept, the empty route as `-`. */
function segments(id: string): string {
  return id === '/' || id === '' ? '-' : id.split('/').map(enc).join('/');
}

function enc(value: string): string {
  return encodeURIComponent(value);
}

/** The problem in an error answer of the server, or a generic one. */
export function problemOf(error: unknown): Problem {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object' && 'code' in error.error) {
    return error.error as Problem;
  }
  if (error instanceof HttpErrorResponse) {
    return { code: 'HTTP-' + error.status, status: error.status, detail: error.message };
  }
  return { code: 'UNKNOWN', status: 0, detail: String(error) };
}
