import type { ElementRef } from './api/types';

/** Start of the identifier of an endpoint of an offered interface: `endpoint:<interface> <METHOD> <path>`. */
export const ENDPOINT = 'endpoint:';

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
    case 'FRONTEND':
      return ['/frontend', ref.id];
    case 'ROUTE':
      return ['/frontend', app, 'route', ref.id];
    case 'OPERATION': {
      // an endpoint of an offered interface: the interface with the operation marked
      if (ref.id.startsWith(ENDPOINT)) {
        const rest = ref.id.slice(ENDPOINT.length);
        const space = rest.indexOf(' ');
        return ['/app', app, 'interface', rest.slice(0, space), 'op', rest.slice(space + 1)];
      }
      return ['/operation', ref.id];
    }
    case 'FRONTEND_ELEMENT':
      return ['/frontend', app, 'element', ref.id];
    case 'CONTRACT_CHANNEL':
    case 'MESSAGE':
    case 'CONTRACT_OPERATION':
      return ['/contract-channel', ref.id];
    case 'ENVIRONMENT':
    case 'PRODUCT_SYSTEM':
    case 'BUSINESS_AREA':
    case 'CATALOG_API':
    case 'DELIVERY':
      return ['/deployment'];
    case 'CATALOG_ENTRY':
      return app ? ['/app', app] : ['/deployment'];
    case 'CHART':
    case 'PROCESS_DELIVERY':
      return ['/deployment', ref.id, app];
    case 'VALUES_FILE':
    case 'RESOURCE':
      return ['/deployment', ref.id.split('/')[0], app];
    case 'PROPERTY':
      // the properties of the application, in the first environment it is delivered to
      return ['/app', app, 'properties'];
    case 'SPECIFICATION':
      return ['/specification', ref.id];
    case 'PROCESS':
    case 'PROCESS_VERSION':
      return ['/app', app, 'process', ref.id];
    case 'PROCESS_STEP': {
      const hash = ref.id.indexOf('#');
      return hash < 0 ? ['/app', app, 'process', ref.id]
        : ['/app', app, 'process', ref.id.substring(0, hash), 'step', ref.id.substring(hash + 1)];
    }
    case 'PROCESS_MESSAGE':
    case 'PROCESS_ERROR':
    case 'WORK_TYPE': {
      const hash = ref.id.indexOf('#');
      return hash < 0 ? ['/app', app, 'process', ref.id]
        : ['/app', app, 'process', ref.id.substring(0, hash), 'element', ref.id.substring(hash + 1)];
    }
    case 'PROCESS_PERFORMER':
      return ['/app', app, 'type', ref.id];
    case 'RELATION':
      // a relation of the system: listed in the view of the system
      return ['/system'];
  }
}
