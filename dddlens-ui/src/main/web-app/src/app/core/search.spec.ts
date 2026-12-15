import { describe, expect, it } from 'vitest';
import { I18n } from './i18n';
import { routeOf } from './routes';
import type { ElementKind, SearchHit } from './api/types';
import { ELEMENT_KINDS, KINDS, groupName, hitNote } from './search';

function hit(kind: ElementKind, role: string | null): SearchHit {
  return { ref: { kind, application: 'order', id: 'shipping', label: 'Shipping' }, role, useCases: null } as SearchHit;
}

describe('Every kind of element in the search', () => {
  it('has a heading of its own in both languages and a page to go to', () => {
    const i18n = new I18n();
    expect(ELEMENT_KINDS).toHaveLength(37);
    for (const language of ['de', 'en'] as const) {
      i18n.language.set(language);
      const headings = ELEMENT_KINDS.map((kind) => groupName(i18n, kind));
      expect(new Set(headings).size, language).toBe(ELEMENT_KINDS.length);
      expect(headings.every((heading) => !!heading), language).toBe(true);
    }
    for (const kind of ELEMENT_KINDS) {
      const route = routeOf({ kind, application: 'order', id: 'orders.yaml#orders', label: 'Bestellungen' });
      expect(route[0], kind).toMatch(/^\//);
    }
  });

  it('names in each hit what it is, in both languages, the kind of every kind but the type distinct', () => {
    const i18n = new I18n();
    const kinds = ELEMENT_KINDS.filter((kind) => kind !== 'TYPE');
    expect(Object.keys(KINDS).sort()).toEqual([...kinds].sort());
    for (const language of ['de', 'en'] as const) {
      i18n.language.set(language);
      const notes = kinds.map((kind) => hitNote(i18n, hit(kind, null)));
      expect(new Set(notes).size, language).toBe(kinds.length);
      for (const [index, note] of notes.entries()) {
        const kind = kinds[index];
        expect(note, `${language} ${kind}`).toMatch(kind === 'APPLICATION' ? /^[^·]+$/ : /^[^·]+ · order$/);
      }
    }
    i18n.language.set('de');
    expect(hitNote(i18n, hit('PROCESS_STEP', 'service-task'))).toBe('Prozesselement: service-task · order');
    expect(hitNote(i18n, hit('PROCESS', null))).toBe('Prozess · order');
    expect(hitNote(i18n, hit('RESOURCE', 'Deployment'))).toBe('Ressource: Deployment · order');
    expect(hitNote(i18n, hit('CHART', null))).toBe('Chart · order');
    expect(hitNote(i18n, hit('OPERATION', 'GET'))).toBe('Operation: GET · order');
    expect(hitNote(i18n, hit('TYPE', 'AGGREGATE_ROOT'))).toBe('AGGREGATE_ROOT · order');
    expect(hitNote(i18n, hit('TYPE', null))).toBe('Typ ohne Rolle · order');
    i18n.language.set('en');
    expect(hitNote(i18n, hit('RESOURCE', 'Deployment'))).toBe('resource: Deployment · order');
  });

  it('leads a step to its page, the other elements of a process to their place in it and a performer to its class', () => {
    expect(routeOf({ kind: 'PROCESS', application: 'order', id: 'shipping', label: 'Shipping' }))
      .toEqual(['/app', 'order', 'process', 'shipping']);
    expect(routeOf({ kind: 'PROCESS_VERSION', application: 'order', id: 'shipping@2', label: 'Shipping' }))
      .toEqual(['/app', 'order', 'process', 'shipping@2']);
    expect(routeOf({ kind: 'PROCESS_STEP', application: 'order', id: 'shipping#Task_pick', label: 'Pick' }))
      .toEqual(['/app', 'order', 'process', 'shipping', 'step', 'Task_pick']);
    for (const kind of ['PROCESS_MESSAGE', 'PROCESS_ERROR', 'WORK_TYPE'] as const) {
      expect(routeOf({ kind, application: 'order', id: 'shipping#Task_pick', label: 'Pick' }), kind)
        .toEqual(['/app', 'order', 'process', 'shipping', 'element', 'Task_pick']);
    }
    expect(routeOf({ kind: 'PROCESS_PERFORMER', application: 'order', id: 'com.acme.PickWorker', label: 'x' }))
      .toEqual(['/app', 'order', 'type', 'com.acme.PickWorker']);
  });

  it('leads an endpoint to its interface with the operation marked, an operation of a specification to its page', () => {
    expect(routeOf({ kind: 'OPERATION', application: 'order', id: 'endpoint:com.acme.OrderApi GET /orders/{id}',
      label: 'GET /orders/{id}' })).toEqual(['/app', 'order', 'interface', 'com.acme.OrderApi', 'op', 'GET /orders/{id}']);
    expect(routeOf({ kind: 'OPERATION', application: 'order', id: 'orders.yaml#findOrder', label: 'findOrder' }))
      .toEqual(['/operation', 'orders.yaml#findOrder']);
  });

  it('leads a relation of the system to the view of the system and names the interface it calls', () => {
    expect(routeOf({ kind: 'RELATION', application: 'order', id: 'order com.acme.PaymentClient → payment',
      label: 'PaymentClient → payment' })).toEqual(['/system']);
    const i18n = new I18n();
    i18n.language.set('de');
    expect(hitNote(i18n, hit('RELATION', 'PaymentApi'))).toBe('Beziehung: PaymentApi · order');
  });

  it('leads messages and operations of a contract to their channel', () => {
    for (const kind of ['MESSAGE', 'CONTRACT_OPERATION'] as const) {
      expect(routeOf({ kind, application: null, id: 'orders.yaml#orders', label: 'OrderPlaced' }))
        .toEqual(['/contract-channel', 'orders.yaml#orders']);
    }
  });

  it('leads resources, charts and values files to the tree of the application in their environment', () => {
    expect(routeOf({ kind: 'RESOURCE', application: 'order', id: 'prod/shop/Deployment/order', label: 'Deployment order' }))
      .toEqual(['/deployment', 'prod', 'order']);
    expect(routeOf({ kind: 'CHART', application: 'order', id: 'prod', label: 'order 1.0.0' }))
      .toEqual(['/deployment', 'prod', 'order']);
    expect(routeOf({ kind: 'PROCESS_DELIVERY', application: 'order', id: 'prod', label: 'Order · prod' }))
      .toEqual(['/deployment', 'prod', 'order']);
    expect(routeOf({ kind: 'VALUES_FILE', application: 'order', id: 'prod/values-prod.yaml', label: 'values-prod.yaml' }))
      .toEqual(['/deployment', 'prod', 'order']);
    expect(routeOf({ kind: 'ENVIRONMENT', application: null, id: 'prod', label: 'prod' })).toEqual(['/deployment']);
  });
});
