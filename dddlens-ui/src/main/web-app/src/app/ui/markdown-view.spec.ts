import { blocks, spans } from './markdown-view';

describe('Markdown of the reports', () => {
  it('reads headings, tables, lists, code and paragraphs', () => {
    const read = blocks([
      '# Report',
      '',
      '| Severity | Code |',
      '|---|---|',
      '| ERROR | `DDDLENS-104` rule web matches no type. |',
      '',
      '- one',
      '- **two**',
      '',
      '```',
      'mvn verify',
      '```',
      'A paragraph',
      'over two lines.',
    ].join('\n'));

    expect(read.map((block) => block.kind)).toEqual(['heading', 'table', 'list', 'code', 'paragraph']);
    const table = read[1];
    expect(table.kind === 'table' && table.rows[0][1]).toEqual([{ kind: 'code', text: 'DDDLENS-104' },
      { kind: 'text', text: ' rule web matches no type.' }]);
    expect(read[1].line).toBe(3);
    expect(read[4].text).toBe('A paragraph over two lines.');
  });

  it('keeps everything else as text, also markup', () => {
    expect(spans('<script>alert(1)</script> [link](http://x)')).toEqual([
      { kind: 'text', text: '<script>alert(1)</script> [link](http://x)' }]);
  });
});
