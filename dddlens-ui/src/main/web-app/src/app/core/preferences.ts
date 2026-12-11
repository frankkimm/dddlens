import { Injectable, signal } from '@angular/core';

export type Appearance = 'system' | 'light' | 'dark';
/** The development environment the server opens source files in; a stored choice file:// counts as IntelliJ. */
export type Ide = 'idea' | 'vscode';
/** Which form of the images to open: from PlantUML or from nomnoml. */
export type ImageForm = 'plantuml' | 'nomnoml';
/** Which links a diagram gets in the list of images: both forms, or only the one from nomnoml or from PlantUML. */
export type DiagramLinks = 'both' | 'nomnoml' | 'plantuml';

function read<T extends string>(key: string, allowed: readonly T[], fallback: T): T {
  try {
    const value = localStorage.getItem(key);
    return allowed.includes(value as T) ? (value as T) : fallback;
  } catch {
    return fallback;
  }
}

function write(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // kept for this page only
  }
}

/** Personal settings, kept in the browser and not in the workspace (concept, section 7). */
@Injectable({ providedIn: 'root' })
export class Preferences {
  readonly appearance = signal<Appearance>(read('dddlens.appearance', ['system', 'light', 'dark'], 'system'));
  readonly ide = signal<Ide>(read('dddlens.ide', ['idea', 'vscode'], 'idea'));
  readonly imageForm = signal<ImageForm>(read('dddlens.imageForm', ['plantuml', 'nomnoml'], 'plantuml'));
  readonly diagramLinks = signal<DiagramLinks>(read('dddlens.diagramLinks', ['both', 'nomnoml', 'plantuml'],
    'both'));
  readonly recent = signal<string[]>(this.readRecent());

  constructor() {
    this.apply(this.appearance());
  }

  setAppearance(appearance: Appearance): void {
    this.appearance.set(appearance);
    write('dddlens.appearance', appearance);
    this.apply(appearance);
  }

  setIde(ide: Ide): void {
    this.ide.set(ide);
    write('dddlens.ide', ide);
  }

  setImageForm(form: ImageForm): void {
    this.imageForm.set(form);
    write('dddlens.imageForm', form);
  }

  setDiagramLinks(links: DiagramLinks): void {
    this.diagramLinks.set(links);
    write('dddlens.diagramLinks', links);
  }

  remember(workspaceFile: string): void {
    const list = [workspaceFile, ...this.recent().filter((file) => file !== workspaceFile)].slice(0, 5);
    this.recent.set(list);
    write('dddlens.recent', JSON.stringify(list));
  }

  private apply(appearance: Appearance): void {
    if (appearance === 'system') {
      document.documentElement.removeAttribute('data-theme');
    } else {
      document.documentElement.setAttribute('data-theme', appearance);
    }
  }

  private readRecent(): string[] {
    try {
      const parsed: unknown = JSON.parse(localStorage.getItem('dddlens.recent') ?? '[]');
      return Array.isArray(parsed) ? parsed.filter((item): item is string => typeof item === 'string') : [];
    } catch {
      return [];
    }
  }
}
