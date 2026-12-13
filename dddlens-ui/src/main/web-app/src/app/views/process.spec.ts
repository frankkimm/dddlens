import { describe, expect, it } from 'vitest';
import type { ProcessElementRow, ProcessView } from '../core/api/types';
import { calledSystems, elementIdOf, excerptOf, marks } from './process';

const row = (id: string, needsCode: boolean, performers: number): ProcessElementRow => ({
  ref: { kind: 'PROCESS_STEP', application: 'order', id: 'shipping#' + id, label: id },
  kind: 'service-task', event: null, workType: needsCode ? 'shipping.' + id : null, companions: [],
  performers: Array.from({ length: performers }, () => ({
    type: { kind: 'TYPE', application: 'order', id: 'com.acme.Worker', label: 'Worker' },
    method: 'handle', application: 'order', basis: 'literal', line: 0, constant: null,
  })),
  line: 0, details: [], needsCode, code: [], called: null, calls: [],
});

describe('The marks of a process drawing', () => {
  it('marks steps handing work to code as bound or open, and those a finding names', () => {
    const view = { elements: [row('pick', true, 1), row('pack', true, 0), row('start', false, 0)],
      findings: ['Step pack has the work type shipping.pack no code performs.'] } as ProcessView;

    expect(marks(view)).toEqual({ bound: ['pick'], open: ['pack'], finding: ['pack'] });
  });

  it('takes the identifier in the file from key#element', () => {
    expect(elementIdOf(row('Task_pick', false, 0))).toBe('Task_pick');
  });
});

describe('The excerpt of a model', () => {
  it('shows three lines before and ten after the start tag, within the text', () => {
    const text = Array.from({ length: 20 }, (_, index) => 'line ' + (index + 1)).join('\r\n');

    expect(excerptOf(text, 2).map((line) => line.number)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]);
    expect(excerptOf(text, 15).map((line) => line.text)).toEqual(['line 12', 'line 13', 'line 14', 'line 15',
      'line 16', 'line 17', 'line 18', 'line 19', 'line 20']);
  });
});

describe('The systems the steps call', () => {
  it('notes at each step the systems it calls, steps without calls stay without note', () => {
    const pick = { ...row('pick', true, 1), calls: [
      { participant: { kind: 'APPLICATION', application: null, id: 'stock', label: 'stock' }, target: null, client: null,
        label: 'stock (StockApi)' },
      { participant: { kind: 'EXTERNAL', application: null, id: 'ledger', label: 'ledger' }, target: null, client: null,
        label: 'ledger (booked)' }] } as ProcessElementRow;
    const view = { elements: [pick, row('pack', true, 0)], findings: [] } as unknown as ProcessView;

    expect(calledSystems(view)).toEqual({ pick: '→ stock (StockApi), ledger (booked)' });
  });
});
