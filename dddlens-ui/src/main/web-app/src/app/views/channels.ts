import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { ChannelRow, PropertyCell } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/**
 * The message channels of an application: key, values per profile, message types and the contract channel each is
 * assigned to with what the assignment rests on. A channel without assignment can be assigned to a contract channel,
 * which is written into the workspace file.
 */
@Component({
  selector: 'dl-channels',
  imports: [RefLink, ProblemNote, RouterLink],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card scroll-x">
          <h1 class="title">{{ i18n.t('channelsPage') }}</h1>
          @if (v.channels.length === 0) {
            <p class="sub">{{ i18n.t('noChannels') }}</p>
          } @else {
            <table class="t">
              <thead><tr><th scope="col">{{ i18n.t('name') }}</th><th scope="col">{{ i18n.t('technologyDirection') }}</th>
                <th scope="col">{{ i18n.t('valuesPerProfile') }}</th>
                @if (deployed()) { <th scope="col">{{ i18n.t('ops.properties') }}</th> }
                <th scope="col">{{ i18n.t('messageTypes') }}</th>
                <th scope="col">{{ i18n.t('contractChannel') }}</th></tr></thead>
              <tbody>
                @for (channel of v.channels; track $index) {
                  <tr>
                    <td class="mono">{{ channel.name }}
                      @if (channel.adapter) { <br><dl-ref [ref]="channel.adapter" /> }</td>
                    <td>{{ channel.technology }} {{ channel.direction === 'in' ? '←' : '→' }}</td>
                    <td class="mono">@for (value of channel.values; track value) { {{ value }}<br> }</td>
                    @if (deployed()) {
                      <td>@for (cell of perEnvironment(channel); track cell.environment) {
                        <a [routerLink]="['/deployment', cell.environment, app(), 'properties']">{{ cell.environment }}</a>:
                        <span class="mono">{{ cell.source === 'SECRET' ? i18n.t('ops.secretValue') : cell.value ?? i18n.t('ops.noValue') }}</span><br>
                      }</td>
                    }
                    <td>@for (type of channel.messageTypes; track type.id; let last = $last) {
                      <dl-ref [ref]="type" />@if (!last) {, }
                    }</td>
                    <td>
                      @if (channel.contractChannel) {
                        <a [routerLink]="['/contract-channel', channel.contractChannel]">{{ channel.contractTitle ?? channel.contractChannel }}</a> ({{ basis(channel) }})
                        <br><span class="mono sub">{{ channel.contractChannel }}</span>
                      } @else if (v.contractChannels.length > 0) {
                        <label class="visually-hidden" [attr.for]="'contract-' + $index">{{ i18n.t('contractChannel') }}</label>
                        <select class="field" [id]="'contract-' + $index" (change)="choose(channel, $any($event.target).value)">
                          <option value="">–</option>
                          @for (candidate of options(channel, v.contractChannels); track candidate) {
                            <option [value]="candidate">{{ candidate }}</option>
                          }
                        </select>
                        <button class="btn small" type="button" [disabled]="!chosen()[key(channel)]"
                          (click)="assign(channel)">{{ i18n.t('assignChannel') }}</button>
                      } @else { – }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
            <p class="sub">{{ i18n.t('channelHelp') }}</p>
            @if (failure(); as message) { <p class="error" role="alert">{{ message }}</p> }
          }
        </section>
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 8px; }`,
})
export class ChannelsPage {
  readonly app = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.app(), (app) => this.api.channels(app));
  /** The values of the properties per environment, for the channels whose key the deliveries set. */
  protected readonly properties = load(() => this.app(), (app) => this.api.properties(app, true));
  protected readonly deployed = computed(() => (this.properties.value()?.rows.length ?? 0) > 0);
  protected readonly chosen = signal<Record<string, string>>({});
  protected readonly failure = signal<string | undefined>(undefined);

  /** The text of what an assignment rests on. */
  protected basis(channel: ChannelRow): string {
    const key = ('basis' + (channel.basis ?? '').charAt(0).toUpperCase() + (channel.basis ?? '').slice(1)) as TextKey;
    return this.i18n.t(key) ?? channel.basis ?? '';
  }

  /** The values of the key of a channel per environment it is delivered to. */
  protected perEnvironment(channel: ChannelRow): PropertyCell[] {
    return this.properties.value()?.rows.find((row) => row.key === channel.configKey)?.values ?? [];
  }

  /** The contract channels to choose from: the candidates of the run first, else all. */
  protected options(channel: ChannelRow, all: string[]): string[] {
    return channel.candidates.length > 0 ? channel.candidates : all;
  }

  /** The key the workspace assigns: the configuration key, else the name. */
  protected key(channel: ChannelRow): string {
    return channel.configKey ?? channel.name;
  }

  protected choose(channel: ChannelRow, contract: string): void {
    this.chosen.update((chosen) => ({ ...chosen, [this.key(channel)]: contract }));
  }

  /** Writes the assignment into the workspace file. */
  protected assign(channel: ChannelRow): void {
    this.failure.set(undefined);
    this.api.assignChannel(this.app(), this.key(channel), this.chosen()[this.key(channel)]).then(
      () => this.view.reload(), (error: unknown) => this.failure.set(problemOf(error).detail));
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.app(), link: ['/app', this.app()] },
      { label: this.i18n.t('channelsPage'), link: ['/app', this.app(), 'channels'] }], 'helpChannels', []));
  }
}
