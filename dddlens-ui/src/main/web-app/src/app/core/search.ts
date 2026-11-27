import type { SearchHit } from './api/types';
import { I18n, TextKey } from './i18n';

/** Names of the groups of hits by kind. */
const GROUPS: Record<string, TextKey> = {
  APPLICATION: 'applications', USE_CASE: 'useCases', TYPE: 'types', INTERFACE: 'interfaces', PART: 'parts',
  MODULE: 'modules', TABLE: 'tables', CHANNEL: 'channels', EXTERNAL: 'externals', SYSTEM: 'system',
};

/**
 * The name of a group of hits.
 *
 * @param i18n the texts
 * @param kind the kind of the hits
 * @returns the name
 */
export function groupName(i18n: I18n, kind: string): string {
  return i18n.t(GROUPS[kind] ?? 'types');
}

/**
 * The second line of a hit: the role of a type, use case or interface, the classification of a part, the number of
 * use cases of an application or of those reaching a target, and the application it belongs to.
 *
 * @param i18n the texts
 * @param hit  the hit
 * @returns the line
 */
export function hitNote(i18n: I18n, hit: SearchHit): string {
  const what = hit.ref.kind === 'TYPE' ? (hit.role ?? i18n.t('typeWithoutRole')) : hit.role ?? '';
  const used = hit.useCases === null || hit.useCases === undefined ? ''
    : i18n.t('hitUseCases').replace('{n}', String(hit.useCases));
  const application = hit.ref.kind === 'APPLICATION' ? '' : hit.ref.application;
  return [what, used, application].filter((text) => !!text).join(' · ');
}
