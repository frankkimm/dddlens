import { Injectable, signal } from '@angular/core';
import type { ElementRef, FileLink } from './api/types';
import type { TextKey } from './i18n';

/** One step of the path from the system to the current view. */
export interface Crumb {
  label: string;
  link: string[];
  query?: Record<string, string>;
}

/** What the current view tells the frame around it: its path, its help and its files. */
@Injectable({ providedIn: 'root' })
export class Page {
  readonly crumbs = signal<Crumb[]>([]);
  readonly help = signal<TextKey | undefined>(undefined);
  readonly files = signal<FileLink[]>([]);
  readonly via = signal<ElementRef | undefined>(undefined);

  set(crumbs: Crumb[], help: TextKey, files: FileLink[] = [], via?: ElementRef): void {
    this.crumbs.set(crumbs);
    this.help.set(help);
    this.files.set(files);
    this.via.set(via);
  }
}

/** The first steps of every path below an application. */
export function appCrumbs(systemLabel: string, app: string): Crumb[] {
  return [
    { label: systemLabel, link: ['/system'] },
    { label: app, link: ['/app', app] },
  ];
}
