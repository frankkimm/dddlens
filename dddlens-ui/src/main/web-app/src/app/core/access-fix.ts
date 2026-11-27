import { Injectable, signal } from '@angular/core';

/** The table of a use case whose access the panel "Zugriff festlegen" sets. */
export interface AccessTarget {
  app: string;
  /** qualified name of the entry of the use case */
  useCase: string;
  table: string;
}

/** Opens and closes the panel to set the access of a table; one panel for all views. */
@Injectable({ providedIn: 'root' })
export class AccessFix {
  readonly target = signal<AccessTarget | undefined>(undefined);
  private opener?: HTMLElement | null;

  open(target: AccessTarget): void {
    this.opener = document.activeElement as HTMLElement | null;
    this.target.set(target);
  }

  close(): void {
    this.target.set(undefined);
    // focus goes back to the button that opened the panel
    setTimeout(() => this.opener?.focus(), 0);
  }
}
