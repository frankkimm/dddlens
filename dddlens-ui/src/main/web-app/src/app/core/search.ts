import type { ElementKind, SearchHit } from './api/types';
import { I18n, TextKey } from './i18n';

/** Names of the groups of hits by kind; every kind of element needs one, or the build fails. */
const GROUPS: Record<ElementKind, TextKey> = {
  APPLICATION: 'applications', USE_CASE: 'useCases', TYPE: 'types', INTERFACE: 'interfaces', PART: 'parts',
  MODULE: 'modules', TABLE: 'tables', CHANNEL: 'channels', EXTERNAL: 'externals', SYSTEM: 'system',
  FRONTEND: 'searchFrontends', ROUTE: 'routes', FRONTEND_ELEMENT: 'frontendElements',
  SPECIFICATION: 'specifications', OPERATION: 'operations', CONTRACT_CHANNEL: 'contractChannels',
  MESSAGE: 'contractMessages', CONTRACT_OPERATION: 'contractOperations',
  PROCESS: 'processes', PROCESS_VERSION: 'processVersions', PROCESS_STEP: 'processSteps',
  PROCESS_MESSAGE: 'processMessages', PROCESS_ERROR: 'processErrors', WORK_TYPE: 'workTypes',
  PROCESS_PERFORMER: 'processPerformers',
  ENVIRONMENT: 'ops.searchEnvironments', DELIVERY: 'ops.searchDeliveries', RESOURCE: 'ops.searchResources',
  CHART: 'ops.searchCharts', VALUES_FILE: 'ops.searchValues', CATALOG_ENTRY: 'ops.searchCatalog',
  PRODUCT_SYSTEM: 'ops.searchProductSystems', BUSINESS_AREA: 'ops.searchBusinessAreas', CATALOG_API: 'ops.searchCatalogApis',
  PROCESS_DELIVERY: 'ops.searchProcessDeliveries', PROPERTY: 'ops.searchProperties', RELATION: 'relations',
};

/**
 * What a hit is, named in each hit next to its name: names alone (a code, a message, a class, an environment) do not
 * tell it. Every kind but the type needs one, or the build fails; a type names its role instead.
 */
export const KINDS: Record<Exclude<ElementKind, 'TYPE'>, TextKey> = {
  APPLICATION: 'hitApplication', USE_CASE: 'hitUseCase', INTERFACE: 'hitInterface', PART: 'hitPart',
  MODULE: 'hitModule', TABLE: 'hitTable', CHANNEL: 'hitChannel', EXTERNAL: 'hitExternal', SYSTEM: 'hitSystem',
  FRONTEND: 'hitFrontend', ROUTE: 'hitRoute', FRONTEND_ELEMENT: 'hitFrontendElement',
  SPECIFICATION: 'hitSpecification', OPERATION: 'hitOperation', CONTRACT_CHANNEL: 'hitContractChannel',
  MESSAGE: 'hitMessage', CONTRACT_OPERATION: 'hitContractOperation',
  PROCESS: 'hitProcess', PROCESS_VERSION: 'hitProcessVersion', PROCESS_STEP: 'hitProcessStep',
  PROCESS_MESSAGE: 'hitProcessMessage', PROCESS_ERROR: 'hitProcessError', WORK_TYPE: 'hitWorkType',
  PROCESS_PERFORMER: 'hitProcessPerformer',
  ENVIRONMENT: 'hitEnvironment', DELIVERY: 'hitDelivery', RESOURCE: 'hitResource', CHART: 'hitChart',
  VALUES_FILE: 'hitValuesFile', CATALOG_ENTRY: 'hitCatalogEntry', PRODUCT_SYSTEM: 'hitProductSystem',
  BUSINESS_AREA: 'hitBusinessArea', CATALOG_API: 'hitCatalogApi', PROCESS_DELIVERY: 'hitProcessDelivery',
  PROPERTY: 'hitProperty', RELATION: 'hitRelation',
};

/**
 * The name of a group of hits.
 *
 * @param i18n the texts
 * @param kind the kind of the hits
 * @returns the name
 */
export function groupName(i18n: I18n, kind: string): string {
  return i18n.t(GROUPS[kind as ElementKind] ?? 'types');
}

/**
 * The second line of a hit: what it is, the role of a type, use case or interface, the classification of a part, the number of
 * use cases of an application or of those reaching a target, and the application it belongs to.
 *
 * @param i18n the texts
 * @param hit  the hit
 * @returns the line
 */
export function hitNote(i18n: I18n, hit: SearchHit): string {
  const what = hit.ref.kind === 'TYPE' ? (hit.role ?? i18n.t('typeWithoutRole'))
    : [i18n.t(KINDS[hit.ref.kind]), hit.role].filter((text) => !!text).join(': ');
  const used = hit.useCases === null || hit.useCases === undefined ? ''
    : i18n.t('hitUseCases').replace('{n}', String(hit.useCases));
  const application = hit.ref.kind === 'APPLICATION' ? '' : hit.ref.application;
  return [what, used, application].filter((text) => !!text).join(' · ');
}

/** Every kind of element, in the order of the UI API; a kind missing here fails the build. */
export const ELEMENT_KINDS = Object.keys(GROUPS) as ElementKind[];
