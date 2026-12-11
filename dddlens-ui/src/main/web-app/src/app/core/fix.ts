import { Injectable, signal } from '@angular/core';

/** The type whose assignment the panel "Beheben" corrects. */
export interface FixTarget {
  app: string;
  type: string;
  label: string;
  /** opens the panel with the proposal of the analysis chosen */
  adopt?: boolean;
  /** opens the panel with removing the single assignment chosen, e.g. for an entry a convention covers */
  remove?: boolean;
}

/** Opens and closes the panel to correct a type; one panel for all views. */
@Injectable({ providedIn: 'root' })
export class Fix {
  readonly target = signal<FixTarget | undefined>(undefined);
  private opener?: HTMLElement | null;

  open(target: FixTarget): void {
    this.opener = document.activeElement as HTMLElement | null;
    this.target.set(target);
  }

  close(): void {
    this.target.set(undefined);
    // focus goes back to the button that opened the panel
    setTimeout(() => this.opener?.focus(), 0);
  }
}
