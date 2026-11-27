import type { ElementRef } from './api/types';

/** The address of the view of an element: the target of every click (concept, section 3). */
export function routeOf(ref: ElementRef): string[] {
  const app = ref.application ?? '';
  switch (ref.kind) {
    case 'SYSTEM':
      return ['/system'];
    case 'APPLICATION':
      return ['/app', ref.id];
    case 'MODULE':
      return ['/app', app];
    case 'PART':
      return ['/app', app, 'part', ref.id];
    case 'USE_CASE':
      return ['/app', app, 'usecase', ref.id];
    case 'TYPE':
      return ['/app', app, 'type', ref.id];
    case 'INTERFACE':
      return ['/app', app, 'interface', ref.id];
    case 'TABLE':
      return ['/reach', 'table', ref.id];
    case 'CHANNEL':
      return ['/reach', 'channel', ref.id];
    case 'EXTERNAL':
      return ['/reach', 'external', ref.id];
  }
}
