import { Pipe, PipeTransform, inject } from '@angular/core';
import { I18n } from '../core/i18n';

/** Time of a run in the language of the UI, e.g. "20.11.2026, 08:40". */
@Pipe({ name: 'when', pure: false })
export class WhenPipe implements PipeTransform {
  private readonly i18n = inject(I18n);

  transform(value: string | null | undefined): string {
    if (!value) {
      return '';
    }
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return value;
    }
    return new Intl.DateTimeFormat(this.i18n.language() === 'de' ? 'de-DE' : 'en-GB', {
      dateStyle: 'medium', timeStyle: 'short',
    }).format(date);
  }
}

/** A count with the grouping of the language of the UI, e.g. "31.200" or "31,200". */
@Pipe({ name: 'count', pure: false })
export class CountPipe implements PipeTransform {
  private readonly i18n = inject(I18n);

  transform(value: number | null | undefined): string {
    return value === null || value === undefined ? '' : new Intl.NumberFormat(
      this.i18n.language() === 'de' ? 'de-DE' : 'en-GB').format(value);
  }
}

/** Name of a value of the model in the language of the UI. */
@Pipe({ name: 'name', pure: false })
export class NamePipe implements PipeTransform {
  private readonly i18n = inject(I18n);

  transform(value: string | null | undefined): string {
    return this.i18n.name(value);
  }
}

/** A duration in seconds as the UI shows it, e.g. "42 s" or "2 min 05 s". */
export function duration(seconds: number): string {
  const whole = Math.max(0, Math.round(seconds));
  if (whole < 60) {
    return `${whole} s`;
  }
  const minutes = Math.floor(whole / 60);
  const rest = whole % 60;
  return `${minutes} min ${rest < 10 ? '0' : ''}${rest} s`;
}
