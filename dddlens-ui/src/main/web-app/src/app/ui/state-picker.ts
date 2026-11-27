import { Component, OnDestroy, computed, inject, input, model, signal } from '@angular/core';
import { ApiService, problemOf } from '../core/api/api.service';
import type { CodeState, CodeStateCheck, CodeStates } from '../core/api/types';
import { I18n } from '../core/i18n';

/** How long typing pauses before the state is checked. */
const CHECK_MILLIS = 400;

/** Most entries of a group shown at once; typing narrows them. */
const GROUP_LIMIT = 30;

let pickers = 0;

/** A group of the list: commits, branches or tags. */
interface Group {
  readonly key: 'commits' | 'branches' | 'tags';
  readonly entries: readonly CodeState[];
}

/**
 * A field for a state of the code: free text for any branch, tag, commit or expression of git, with the last commits,
 * branches and tags of the project to pick from on click and while typing. What is typed is checked against the
 * repository and the commit it names is shown below the field.
 */
@Component({
  selector: 'dl-state-picker',
  template: `
    <div class="picker" (focusout)="left($event)">
      <label [for]="id + '-input'">{{ label() }}</label>
      <div class="box">
      <input class="field mono" type="text" autocomplete="off" spellcheck="false" [id]="id + '-input'"
        role="combobox" aria-autocomplete="list" [attr.aria-expanded]="open()" [attr.aria-controls]="id + '-list'"
        [attr.aria-activedescendant]="active() >= 0 ? id + '-option-' + active() : null"
        [attr.aria-describedby]="id + '-hint'" [attr.aria-invalid]="check()?.problem ? true : null"
        [placeholder]="placeholder()" [value]="value()" (input)="typed($any($event.target).value)"
        (click)="open.set(true)" (keydown)="key($event)">
      @if (open() && flat().length > 0) {
        <div class="list" role="listbox" [id]="id + '-list'" [attr.aria-label]="label()">
          @for (group of groups(); track group.key) {
            <div role="group" [attr.aria-labelledby]="id + '-' + group.key">
              <div class="group" [id]="id + '-' + group.key" role="presentation">{{ i18n.t(groupLabel[group.key]) }}</div>
              @for (entry of group.entries; track entry.name + entry.commit) {
                <div class="option" role="option" [id]="id + '-option-' + index(entry)"
                  [class.active]="active() === index(entry)" [attr.aria-selected]="active() === index(entry)"
                  tabindex="-1" (mousedown)="$event.preventDefault()" (click)="choose(entry)"
                  (keydown.enter)="choose(entry)">
                  <span class="name mono">{{ entry.name }}</span>
                  @if (entry.remote) { <span class="chip">{{ i18n.t('stateRemote') }}</span> }
                  @if (entry.name !== entry.commit.substring(0, 8)) { <span class="sub mono">{{ entry.commit.substring(0, 8) }}</span> }
                  <span class="sub">{{ day(entry.time) }}</span>
                  <span class="subject">{{ entry.subject }}</span>
                </div>
              }
            </div>
          }
        </div>
      }
      </div>
      <small class="hint" [id]="id + '-hint'" aria-live="polite">
        @if (check(); as c) {
          @if (c.found; as f) {
            <span class="mono">{{ f.commit.substring(0, 8) }}</span> · {{ day(f.time) }} · {{ f.subject }}
          } @else if (c.problem) {
            <span class="error">{{ c.problem }}</span>
          }
        } @else if (loadProblem()) {
          <span class="sub">{{ loadProblem() }}</span>
        }
      </small>
    </div>`,
  styles: `
    :host { display: block; }
    .picker { position: relative; display: flex; flex-direction: column; gap: 4px; }
    .box { position: relative; }
    .box > input { width: 100%; box-sizing: border-box; }
    .list { position: absolute; top: calc(100% + 2px); left: 0; right: 0; z-index: 10; max-height: 340px;
      overflow-y: auto; background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius-box);
      box-shadow: 0 6px 20px rgb(0 0 0 / 15%); padding: 4px 0; }
    .group { font-size: 12px; font-weight: 600; color: var(--muted); padding: 6px 12px 2px; text-transform: uppercase;
      letter-spacing: .04em; }
    .option { display: flex; gap: 8px; align-items: baseline; padding: 5px 12px; cursor: pointer; min-width: 0; }
    .option.active, .option:hover { background: var(--accent-soft); }
    .name { font-weight: 600; white-space: nowrap; }
    .subject { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; min-width: 0; }
    .sub { color: var(--muted); white-space: nowrap; }
    .hint { min-height: 1.3em; color: var(--muted); overflow-wrap: anywhere; }
    .error { color: var(--del); }
    .mono { font-family: var(--mono); }`,
})
export class StatePicker implements OnDestroy {
  /** Name of the application whose states are offered. */
  readonly app = input.required<string>();
  /** The states to offer; undefined while they load or if they cannot be read. */
  readonly states = input<CodeStates | undefined>(undefined);
  /** Why the states cannot be offered, shown below the empty field. */
  readonly loadProblem = input<string | undefined>(undefined);
  readonly label = input.required<string>();
  readonly placeholder = input<string>('');
  /** The state as typed or picked. */
  readonly value = model('');

  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly id = `state-picker-${++pickers}`;
  protected readonly open = signal(false);
  protected readonly active = signal(-1);
  protected readonly check = signal<CodeStateCheck | undefined>(undefined);
  protected readonly groupLabel = { commits: 'stateCommits', branches: 'stateBranches', tags: 'stateTags' } as const;
  private timer: ReturnType<typeof setTimeout> | undefined;
  private checked = 0;

  protected readonly groups = computed<Group[]>(() => {
    const states = this.states();
    if (!states) {
      return [];
    }
    const query = this.value().trim().toLowerCase();
    const matches = (entry: CodeState) => !query || entry.name.toLowerCase().includes(query)
      || entry.commit.startsWith(query) || entry.subject.toLowerCase().includes(query);
    const groups: Group[] = [
      { key: 'commits', entries: states.commits.filter(matches).slice(0, GROUP_LIMIT) },
      { key: 'branches', entries: states.branches.filter(matches).slice(0, GROUP_LIMIT) },
      { key: 'tags', entries: states.tags.filter(matches).slice(0, GROUP_LIMIT) },
    ];
    return groups.filter((group) => group.entries.length > 0);
  });

  protected readonly flat = computed(() => this.groups().flatMap((group) => group.entries));

  protected index(entry: CodeState): number {
    return this.flat().indexOf(entry);
  }

  protected typed(text: string): void {
    this.value.set(text);
    this.open.set(true);
    this.active.set(-1);
    this.scheduleCheck();
  }

  protected choose(entry: CodeState): void {
    this.value.set(entry.name);
    this.open.set(false);
    this.active.set(-1);
    this.check.set({ state: entry.name, found: entry, problem: null });
  }

  protected key(event: KeyboardEvent): void {
    const count = this.flat().length;
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      this.open.set(true);
      if (count > 0) {
        const step = event.key === 'ArrowDown' ? 1 : -1;
        this.active.set((this.active() + step + count) % count);
        document.getElementById(`${this.id}-option-${this.active()}`)?.scrollIntoView({ block: 'nearest' });
      }
    } else if (event.key === 'Enter' && this.open() && this.active() >= 0) {
      event.preventDefault();
      this.choose(this.flat()[this.active()]);
    } else if (event.key === 'Escape' && this.open()) {
      event.preventDefault();
      this.open.set(false);
    }
  }

  protected left(event: FocusEvent): void {
    const target = event.relatedTarget as Node | null;
    if (!target || !(event.currentTarget as HTMLElement).contains(target)) {
      this.open.set(false);
    }
  }

  protected day(time: string | null | undefined): string {
    if (!time) {
      return '';
    }
    const date = new Date(time);
    return Number.isNaN(date.getTime()) ? time : new Intl.DateTimeFormat(
      this.i18n.language() === 'de' ? 'de-DE' : 'en-GB', { dateStyle: 'medium' }).format(date);
  }

  private scheduleCheck(): void {
    clearTimeout(this.timer);
    const text = this.value().trim();
    if (!text) {
      this.check.set(undefined);
      return;
    }
    this.timer = setTimeout(() => {
      const ticket = ++this.checked;
      this.api.checkCodeState(this.app(), text).then((check) => {
        if (ticket === this.checked) {
          this.check.set(check);
        }
      }, (error: unknown) => {
        if (ticket === this.checked) {
          this.check.set({ state: text, found: null, problem: problemOf(error).detail ?? null });
        }
      });
    }, CHECK_MILLIS);
  }

  ngOnDestroy(): void {
    clearTimeout(this.timer);
  }
}
