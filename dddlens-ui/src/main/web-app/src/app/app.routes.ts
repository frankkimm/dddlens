import { Routes } from '@angular/router';
import { AnalysisPage } from './views/analysis';
import { ConfigurationPage } from './views/configuration';
import { ApplicationView } from './views/application';
import { ChangesPage } from './views/changes';
import { HistoryPage } from './views/history';
import { WizardPage } from './views/wizard';
import { InterfaceView } from './views/interface';
import { ReachView } from './views/reach';
import { SearchPage } from './views/search';
import { SettingsView } from './views/settings';
import { StartView } from './views/start';
import { SystemView } from './views/system';
import { TypeView } from './views/type';
import { TypesView } from './views/types';
import { UseCaseView } from './views/use-case';

/** The addresses of the views (concept, section 3); each view has its own (FR-076). */
export const routes: Routes = [
  { path: '', component: StartView, title: 'dddlens' },
  { path: 'system', component: SystemView, title: 'dddlens – System' },
  { path: 'app/:app', component: ApplicationView, title: 'dddlens' },
  { path: 'app/:app/types', component: TypesView, title: 'dddlens' },
  { path: 'app/:app/analysis', component: AnalysisPage, title: 'dddlens' },
  { path: 'app/:app/rules', component: ConfigurationPage, title: 'dddlens' },
  { path: 'app/:app/changes', component: ChangesPage, title: 'dddlens' },
  { path: 'app/:app/history', component: HistoryPage, title: 'dddlens' },
  { path: 'app/:app/compare-states', loadComponent: () => import('./views/compare-states')
    .then((m) => m.CompareStatesPage), title: 'dddlens' },
  { path: 'app/:app/files', loadComponent: () => import('./views/files').then((m) => m.FilesPage), title: 'dddlens' },
  { path: 'app/:app/architecture', loadComponent: () => import('./views/architecture').then((m) => m.ArchitectureView),
    title: 'dddlens' },
  { path: 'app/:app/type/:id', component: TypeView, title: 'dddlens' },
  // the drawing of a part needs the layout library; it is loaded with the first part
  { path: 'app/:app/part/:id', loadComponent: () => import('./views/part').then((m) => m.PartView), title: 'dddlens' },
  { path: 'app/:app/usecase/:id', component: UseCaseView, title: 'dddlens' },
  { path: 'app/:app/interface/:id', component: InterfaceView, title: 'dddlens' },
  { path: 'reach/:kind/:id', component: ReachView, title: 'dddlens' },
  { path: 'search', component: SearchPage, title: 'dddlens' },
  { path: 'settings', component: SettingsView, title: 'dddlens' },
  { path: 'history', component: HistoryPage, title: 'dddlens' },
  { path: 'runs/:id', loadComponent: () => import('./views/run').then((m) => m.RunView), title: 'dddlens' },
  { path: 'log', loadComponent: () => import('./views/log').then((m) => m.LogPage), title: 'dddlens – Log' },
  { path: 'wizard', component: WizardPage, title: 'dddlens' },
  { path: '**', redirectTo: '' },
];
