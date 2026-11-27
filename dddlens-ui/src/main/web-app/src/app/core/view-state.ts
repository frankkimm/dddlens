import { Injectable, signal } from '@angular/core';

/**
 * The states the views show while two states are compared: the views load the newer state; an element that only
 * exists in the older one is shown from there and marked as removed.
 */
@Injectable({ providedIn: 'root' })
export class ViewState {
  /** The older state, a commit or WORKING; unset outside a comparison. */
  readonly from = signal<string | undefined>(undefined);
  /** The newer state. */
  readonly to = signal<string | undefined>(undefined);
  /** The view on screen shows an element that is missing in the newer state. */
  readonly removed = signal(false);
}
