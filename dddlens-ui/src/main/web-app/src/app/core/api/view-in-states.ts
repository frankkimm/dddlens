import { HttpErrorResponse } from '@angular/common/http';

/**
 * Loads a view during a comparison of two states: in the newer state, and an element missing there in the older
 * state. Only the view on screen tells whether it shows a removed element; views loaded beside it, e.g. for the
 * navigation of the frame, leave that mark as it is.
 *
 * @param load   loads the view in a state, or in the current one without a state
 * @param from   the older state; unset outside a comparison
 * @param to     the newer state; unset outside a comparison
 * @param mark   sets whether the view on screen shows a removed element; absent for views loaded beside it
 * @returns the view
 */
export async function viewInStates<T>(load: (state?: string) => Promise<T>, from: string | undefined,
  to: string | undefined, mark?: (removed: boolean) => void): Promise<T> {
  if (!from || !to) {
    mark?.(false);
    return load();
  }
  try {
    const view = await load(to);
    mark?.(false);
    return view;
  } catch (error: unknown) {
    if (error instanceof HttpErrorResponse && error.status === 404) {
      const view = await load(from);
      mark?.(true);
      return view;
    }
    throw error;
  }
}
