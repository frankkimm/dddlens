import { describe, expect, it } from 'vitest';
import { readableSize } from './machine-folder';

describe('Sizes of the caches', () => {
  it('shows bytes without and larger units with one decimal', () => {
    expect(readableSize(0)).toBe('0 B');
    expect(readableSize(1023)).toBe('1023 B');
    expect(readableSize(1536)).toBe('1.5 KB');
    expect(readableSize(5 * 1024 * 1024)).toBe('5.0 MB');
    expect(readableSize(3 * 1024 ** 4)).toBe('3.0 TB');
  });
});
