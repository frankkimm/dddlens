import { duration } from './format';

describe('Durations of runs', () => {
  it('shows seconds below a minute and minutes with two-digit seconds above', () => {
    expect(duration(0)).toBe('0 s');
    expect(duration(42.4)).toBe('42 s');
    expect(duration(59.6)).toBe('1 min 00 s');
    expect(duration(125)).toBe('2 min 05 s');
    expect(duration(-3)).toBe('0 s');
  });
});
