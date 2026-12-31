import { HttpErrorResponse } from '@angular/common/http';
import { problemMessage } from './problem-message';
import { RupeesPipe } from './rupees.pipe';

describe('RupeesPipe', () => {
  it.each([
    [149900, '₹1,499.00'],
    [12345678, '₹1,23,456.78'],
    [1, '₹0.01'],
  ])('shows %i paise as %s', (paise, text) => {
    expect(new RupeesPipe().transform(paise)).toBe(text);
  });
});

describe('problemMessage', () => {
  const failure = (status: number, error: unknown = null) =>
    new HttpErrorResponse({ status, error });

  it('repeats explanations meant for people', () => {
    expect(problemMessage(failure(409, { detail: 'Already there.' }))).toBe('Already there.');
  });

  it('explains files that are too large', () => {
    expect(problemMessage(failure(413))).toContain('10 MB');
  });

  it.each([failure(500, { detail: 'internal' }), failure(409), failure(0), new Error('boom')])(
    'is general about anything else',
    (error) => {
      expect(problemMessage(error)).toContain('Something went wrong');
    },
  );
});
