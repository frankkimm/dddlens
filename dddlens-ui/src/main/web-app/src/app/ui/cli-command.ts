import { Component, Injectable, computed, inject, input, signal } from '@angular/core';
import { ApiService } from '../core/api/api.service';
import { I18n } from '../core/i18n';

/** The path of the open workspace file, asked once, for commands of the command line. */
@Injectable({ providedIn: 'root' })
export class WorkspaceFile {
  private readonly api = inject(ApiService);
  readonly path = signal<string | undefined>(undefined);
  private asked = false;

  /** Asks the server for the path unless it did already. */
  load(): void {
    if (this.asked) {
      return;
    }
    this.asked = true;
    this.api.status().then((status) => this.path.set(status.file ?? undefined), () => this.asked = false);
  }
}

/** Quotes an argument for a shell when it holds spaces or quotes. */
export function argument(value: string): string {
  return /^[\w@%+=:,./\\^~-]+$/.test(value) ? value : `"${value.replace(/"/g, '\\"')}"`;
}

/**
 * The command of the command line that does the same as an action of the page, to copy into a terminal, a script or a
 * CI; the page does not run it. {@code {workspace}} in the command stands for the path of the open workspace file.
 */
@Component({
  selector: 'dl-cli-command',
  template: `
    @if (text(); as command) {
      <div class="cli">
        <span class="label">{{ i18n.t('asCommand') }}</span>
        <code class="command">{{ command }}</code>
        <button type="button" class="btn small" (click)="copy(command)">{{ copied() ? i18n.t('copied') : i18n.t('copy') }}</button>
      </div>
    }`,
  styles: `
    .cli { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; margin-top: 8px; font-size: 13px; }
    .label { color: var(--muted); }
    .command { font-family: var(--mono); background: var(--code); border-radius: 6px; padding: 3px 8px;
      overflow-wrap: anywhere; flex: 1; min-width: 0; }`,
})
export class CliCommand {
  /** The command; {workspace} is replaced by the path of the workspace file. */
  readonly command = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly workspace = inject(WorkspaceFile);
  protected readonly copied = signal(false);
  protected readonly text = computed(() => {
    const file = this.workspace.path();
    const command = this.command();
    if (!command.includes('{workspace}')) {
      return command;
    }
    return file ? command.replace('{workspace}', argument(file)) : undefined;
  });

  constructor() {
    this.workspace.load();
  }

  protected copy(command: string): void {
    void navigator.clipboard?.writeText(command).then(() => {
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 2000);
    }, () => undefined);
  }
}
