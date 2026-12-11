import { Component, computed, inject, input, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ApiService } from '../core/api/api.service';
import type { FileLink } from '../core/api/types';
import { I18n } from '../core/i18n';
import { Preferences } from '../core/preferences';

/**
 * The diagrams of a view in its main area, one tab each: the image if the run rendered one, in the form chosen in the
 * settings, otherwise the page that draws the nomnoml text in the browser; with links to both forms.
 */
@Component({
  selector: 'dl-diagrams',
  template: `
    @if (pictures().length > 0) {
      <section class="card" aria-labelledby="diagrams-title">
        <div class="bar">
          <h2 id="diagrams-title" class="h3">{{ i18n.t('images') }}</h2>
          @if (pictures().length > 1) {
            <div class="tabs" role="tablist" [attr.aria-label]="i18n.t('images')">
              @for (picture of pictures(); track picture.label; let i = $index) {
                <button type="button" role="tab" class="btn small" [attr.aria-selected]="i === index()"
                  (click)="chosen.set(i)">{{ picture.label }}</button>
              }
            </div>
          }
          <span class="links">
            @if (shown().path; as path) { <a [href]="url(path)">nomnoml</a> }
            @if (shown().plantUml; as plantUml) { <a [href]="url(plantUml)">PlantUML</a> }
          </span>
        </div>
        <div class="picture">
          @if (image(); as file) {
            <img [src]="url(file)" [alt]="shown().label">
          } @else if (page(); as frame) {
            <iframe [src]="frame" [title]="shown().label"></iframe>
          }
        </div>
      </section>
    }`,
  styles: `
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 8px; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0; font-weight: 600; }
    .tabs, .links { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; font-size: 13px; }
    .tabs [aria-selected="true"] { background: var(--accent); color: var(--on-accent); border-color: var(--accent); }
    .picture { overflow: auto; background: #ffffff; border-radius: var(--radius-box); padding: 8px; }
    .picture img { display: block; max-width: none; }
    .picture iframe { display: block; width: 100%; height: 70vh; border: 0; }`,
})
export class Diagrams {
  /** The files of the view; only the diagrams among them are shown. */
  readonly files = input.required<FileLink[]>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  private readonly preferences = inject(Preferences);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly chosen = signal(0);

  protected readonly pictures = computed(() => this.files().filter((file) => !!file.plantUml
    || (file.path ?? '').endsWith('.svg')));
  protected readonly index = computed(() => Math.min(this.chosen(), this.pictures().length - 1));
  protected readonly shown = computed(() => this.pictures()[this.index()]);
  /**
   * The rendered image in the form chosen in the settings (PlantUML unless chosen otherwise), else in the other form;
   * none if the run rendered no image.
   */
  protected readonly image = computed(() => {
    const file = this.shown();
    const nomnoml = (file.path ?? '').endsWith('.svg') ? file.path : null;
    const plantUml = (file.plantUml ?? '').endsWith('.svg') ? file.plantUml : null;
    return this.preferences.imageForm() === 'nomnoml' ? nomnoml ?? plantUml : plantUml ?? nomnoml;
  });
  /** The page drawing the nomnoml text, if there is no image. */
  protected readonly page = computed<SafeResourceUrl | null>(() => {
    const path = this.shown().path ?? '';
    return path.endsWith('.html') ? this.sanitizer.bypassSecurityTrustResourceUrl(this.api.fileUrl(path)) : null;
  });

  protected url(file: string): string {
    return this.api.fileUrl(file);
  }
}
