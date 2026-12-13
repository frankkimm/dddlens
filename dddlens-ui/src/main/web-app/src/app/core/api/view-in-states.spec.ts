import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';
import { viewInStates } from './view-in-states';

const missing = new HttpErrorResponse({ status: 404 });

/** A view that exists only in the older state. */
function onlyOlder(state?: string): Promise<string> {
  return state === 'new' ? Promise.reject(missing) : Promise.resolve(`view in ${state ?? 'current'}`);
}

describe('Views during a comparison', () => {
  it('shows an element missing in the newer state from the older one and marks it as removed', async () => {
    const marks: boolean[] = [];

    expect(await viewInStates(onlyOlder, 'old', 'new', (removed) => marks.push(removed))).toBe('view in old');
    expect(marks).toEqual([true]);
  });

  it('leaves the mark of the view on screen to views loaded beside it', async () => {
    const marks: boolean[] = [];
    await viewInStates(onlyOlder, 'old', 'new', (removed) => marks.push(removed));

    // the navigation of the frame loads its views afterwards, in the newer state, where they exist
    expect(await viewInStates((state) => Promise.resolve(`frame in ${state}`), 'old', 'new')).toBe('frame in new');
    expect(marks).toEqual([true]);
  });

  it('loads the current state outside a comparison and passes on other errors', async () => {
    const marks: boolean[] = [];

    expect(await viewInStates(onlyOlder, undefined, undefined, (removed) => marks.push(removed)))
      .toBe('view in current');
    expect(marks).toEqual([false]);
    await expect(viewInStates(() => Promise.reject(new HttpErrorResponse({ status: 500 })), 'old', 'new'))
      .rejects.toBeInstanceOf(HttpErrorResponse);
  });
});
