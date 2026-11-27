import { Component, inject, input, output, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import { I18n } from '../core/i18n';

/**
 * Opens the dialog of the operating system on the computer of the server to choose a folder or a YAML file and
 * hands the chosen path on. Hidden if the server has no screen for a dialog; the field beside it stays as it is.
 */
@Component({
  selector: 'dl-browse-button',
  template: `
    @if (available()) {
      <button class="btn" type="button" [disabled]="waiting() || disabled()" (click)="choose()"
        [attr.aria-label]="label() ? i18n.t('browse') + ': ' + label() : null">
        {{ waiting() ? i18n.t('browseWaiting') : i18n.t('browse') }}</button>
    }
    @if (problem(); as p) { <span class="note error" role="alert">{{ p }}</span> }`,
  styles: `:host { display: inline-flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class BrowseButton {
  /** Folder or YAML file. */
  readonly kind = input.required<'directory' | 'yaml' | 'program'>();
  /** Title of the dialog, also part of the name of the button for screen readers. */
  readonly label = input<string>('');
  /** Where the dialog starts: the path in the field beside it. */
  readonly start = input<string | null>(null);
  readonly disabled = input(false);
  /** The chosen path. */
  readonly chosen = output<string>();

  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly available = signal(false);
  protected readonly waiting = signal(false);
  protected readonly problem = signal<string | undefined>(undefined);

  constructor() {
    void this.api.pathDialogAvailable().then((available) => this.available.set(available));
  }

  protected choose(): void {
    this.problem.set(undefined);
    this.waiting.set(true);
    const start = this.start()?.trim();
    this.api.choosePath(this.kind(), this.label(), start ? start : null).then((path) => {
      this.waiting.set(false);
      if (path) {
        this.chosen.emit(path);
      }
    }, (error: unknown) => {
      this.waiting.set(false);
      this.problem.set(problemOf(error).detail);
    });
  }
}
