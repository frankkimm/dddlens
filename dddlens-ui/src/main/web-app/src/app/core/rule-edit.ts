import { Injectable, signal } from '@angular/core';
import type { RuleInput } from './api/types';

/** What the panel for rules and parts changes. */
export interface RuleTarget {
  app: string;
  kind: 'ADD_RULE' | 'CHANGE_RULE' | 'REMOVE_RULE' | 'ADD_PART' | 'CHANGE_PART' | 'REMOVE_PART';
  /** position of the rule for a change or removal */
  index?: number;
  /** the rule to start from */
  rule?: RuleInput;
  /** name of the part for a change or removal */
  part?: string;
  /** the part to start from */
  packages?: string[];
  description?: string | null;
  /** name of a new part, e.g. from the proposal of the modules */
  name?: string;
  /** Maven modules of the part */
  modules?: string[];
  /** a common part (shared kernel) */
  common?: boolean;
  /** a new rule adopts a proposal of the analysis */
  adopted?: boolean;
}

/** Opens and closes the panel for rules and parts; one panel for all views. */
@Injectable({ providedIn: 'root' })
export class RuleEdit {
  readonly target = signal<RuleTarget | undefined>(undefined);
  private opener?: HTMLElement | null;

  open(target: RuleTarget): void {
    this.opener = document.activeElement as HTMLElement | null;
    this.target.set(target);
  }

  close(): void {
    this.target.set(undefined);
    setTimeout(() => this.opener?.focus(), 0);
  }
}
