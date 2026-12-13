import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, problemOf } from '../core/api/api.service';
import type { ContractChannelView } from '../core/api/types';
import { I18n, type TextKey } from '../core/i18n';
import { load } from '../core/load';
import { Page } from '../core/page';
import { Diagrams } from '../ui/diagrams';
import { Graph } from '../ui/graph';
import { HandoverWays } from '../ui/handover-ways';
import { ProblemNote } from '../ui/problem-note';
import { RefLink } from '../ui/ref-link';

/** The contract channels of the workspace with the participants sending to and receiving from each. */
@Component({
  selector: 'dl-contract-channels',
  imports: [RefLink, ProblemNote, RouterLink],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <section class="card scroll-x">
        <h1 class="title">{{ i18n.t('contractChannels') }}</h1>
        @if (v.channels.length === 0) {
          <p class="sub">{{ i18n.t('noContractChannels') }}</p>
        } @else {
          <table class="t">
            <thead><tr><th scope="col">{{ i18n.t('contractChannel') }}</th><th scope="col">{{ i18n.t('address') }}</th>
              <th scope="col">{{ i18n.t('senders') }}</th><th scope="col">{{ i18n.t('receivers') }}</th></tr></thead>
            <tbody>
              @for (channel of v.channels; track channel.key) {
                <tr>
                  <td><a [routerLink]="['/contract-channel', channel.key]">{{ channel.title }}</a>
                    <br><span class="mono sub">{{ channel.key }}</span></td>
                  <td class="mono">{{ channel.address ?? '–' }}</td>
                  <td>@for (sender of channel.senders; track sender.id; let last = $last) { <dl-ref [ref]="sender" />@if (!last) {, } }</td>
                  <td>@for (receiver of channel.receivers; track receiver.id; let last = $last) { <dl-ref [ref]="receiver" />@if (!last) {, } }</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `.title { font-size: 20px; margin-bottom: 8px; }`,
})
export class ContractChannelsPage {
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => 'all', () => this.api.contractChannels());

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('contractChannels'), link: ['/contract-channels'] }], 'helpContractChannels', []));
  }
}

/**
 * One contract channel: description, address, messages and operations, the senders with their distribution per
 * profile, the receivers with the queue they read through, and the findings concerning it.
 */
@Component({
  selector: 'dl-contract-channel',
  imports: [RefLink, ProblemNote, HandoverWays, Diagrams, Graph],
  template: `
    @if (view.problem(); as problem) {
      <dl-problem [problem]="problem" />
    } @else if (view.value(); as v) {
      <div class="stack">
        <section class="card">
          <h1 class="title">{{ v.title }} <span class="chip">{{ i18n.t('contractChannel') }}</span></h1>
          <p class="mono sub">{{ v.key }}</p>
          @if (v.description) { <p>{{ v.description }}</p> }
          <p>{{ i18n.t('address') }}: <span class="mono">{{ v.address ?? '–' }}</span></p>
          <p>{{ i18n.t('messageTypes') }}: {{ v.messages.join(', ') || '–' }}</p>
          @if (v.operations.length > 0) { <p>{{ i18n.t('operations') }}: {{ v.operations.join(', ') }}</p> }
        </section>
        @if (v.nodes.length > 1) {
          <section class="card" aria-labelledby="drawing">
            <h2 id="drawing" class="h3">{{ i18n.t('contractChannelDrawing') }}</h2>
            <dl-graph [nodes]="v.nodes" [edges]="v.edges" [label]="i18n.t('contractChannelDrawing')" />
          </section>
        }
        <dl-diagrams [files]="v.files" />
        @for (side of sides(); track side.label) {
          <section class="card scroll-x">
            <h2 class="h3">{{ side.label }}</h2>
            @if (side.ends.length === 0) { <p class="sub">–</p> } @else {
              <table class="t">
                <thead><tr><th scope="col">{{ i18n.t('endParticipant') }}</th><th scope="col">{{ i18n.t('endChannel') }}</th>
                  <th scope="col">{{ i18n.t(side.detail) }}</th><th scope="col">{{ i18n.t('basis') }}</th></tr></thead>
                <tbody>
                  @for (end of side.ends; track $index) {
                    <tr><td><dl-ref [ref]="end.participant" /></td><td>
                      @if (end.channel.kind === 'CHANNEL') { <span class="mono"><dl-ref [ref]="end.channel" /></span> }
                      @else { <span class="mono">{{ end.channel.label }}</span> }
                      @if (end.adapter) { <br><dl-ref [ref]="end.adapter" /> }</td>
                      <td [class.mono]="!!end.detail">{{ end.detail ?? '–' }}
                        @for (value of end.environments; track value) { <br><small class="mono sub">{{ value }}</small> }</td>
                      <td class="sub">{{ basis(end.basis) }}</td></tr>
                  }
                </tbody>
              </table>
            }
          </section>
        }
        <dl-handover-ways [ways]="v.ways" />
        @if (v.findings.length > 0) {
          <section class="card">
            <h2 class="h3">{{ i18n.t('findings') }}</h2>
            <ul>@for (finding of v.findings; track $index) { <li>{{ finding }}</li> }</ul>
          </section>
        }
        @if (externals().length > 0) {
          <section class="card">
            <h2 class="h3">{{ i18n.t('declareExternal') }}</h2>
            <div class="row">
              <label for="external-system">{{ i18n.t('externalSystem') }}</label>
              <select class="field" id="external-system" (change)="system.set($any($event.target).value)">
                <option value="">–</option>
                @for (name of externals(); track name) { <option [value]="name">{{ name }}</option> }
              </select>
              <label for="external-flow">{{ i18n.t('externalFlow') }}</label>
              <select class="field" id="external-flow" (change)="sends.set($any($event.target).value === 'sends')">
                <option value="receives">{{ i18n.t('externalReceives') }}</option>
                <option value="sends">{{ i18n.t('externalSends') }}</option>
              </select>
              @if (!sends()) {
                <label for="external-subscription">{{ i18n.t('externalSubscription') }}</label>
                <input class="field" id="external-subscription" (input)="subscription.set($any($event.target).value)" />
              }
              <button class="btn small" type="button" [disabled]="!system()" (click)="declare(v.key)">
                {{ i18n.t('declareExternalSave') }}</button>
            </div>
            <p class="sub">{{ i18n.t('channelHelp') }}</p>
            @if (failure(); as message) { <p class="error" role="alert">{{ message }}</p> }
          </section>
        }
      </div>
    } @else {
      <div class="skeleton" role="status" aria-busy="true" [attr.aria-label]="i18n.t('loading')"></div>
    }`,
  styles: `
    .title { font-size: 20px; margin-bottom: 4px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap; overflow-wrap: anywhere; }
    .h3 { font-size: 11px; text-transform: uppercase; letter-spacing: .06em; color: var(--muted); margin: 0 0 8px; font-weight: 600; }
    .row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }`,
})
export class ContractChannelPage {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18n);
  private readonly api = inject(ApiService);
  protected readonly view = load(() => this.id(), (id) => this.api.contractChannel(id));
  /** The external systems of the workspace that can be declared to send or receive. */
  protected readonly externals = signal<string[]>([]);
  protected readonly system = signal('');
  protected readonly sends = signal(false);
  protected readonly subscription = signal('');
  protected readonly failure = signal<string | undefined>(undefined);

  /** Writes into the workspace file that the chosen external system sends to or receives from the channel. */
  protected declare(contract: string): void {
    this.failure.set(undefined);
    const subscription = this.sends() || !this.subscription().trim() ? null : this.subscription().trim();
    this.api.declareExternalChannel(this.system(), this.sends(), contract, subscription).then(
      () => this.view.reload(), (error: unknown) => this.failure.set(problemOf(error).detail));
  }

  /** Senders and receivers with their headings: a sender tells how it distributes, a receiver its queue. */
  protected sides(): { label: string; detail: TextKey; ends: ContractChannelView['senders'] }[] {
    const value = this.view.value();
    return value ? [{ label: this.i18n.t('senders'), detail: 'endDistribution', ends: value.senders },
      { label: this.i18n.t('receivers'), detail: 'endQueue', ends: value.receivers }] : [];
  }

  /** The text of what an assignment rests on, e.g. the workspace file or the address. */
  protected basis(basis: string | null | undefined): string {
    if (!basis) {
      return '';
    }
    const key = ('basis' + basis.charAt(0).toUpperCase() + basis.slice(1)) as TextKey;
    return this.i18n.t(key) ?? basis;
  }

  constructor() {
    const page = inject(Page);
    effect(() => page.set([{ label: this.i18n.t('system'), link: ['/system'] },
      { label: this.i18n.t('contractChannels'), link: ['/contract-channels'] },
      { label: this.view.value()?.title ?? this.id(), link: ['/contract-channel', this.id()] }],
      'helpContractChannels', []));
    this.api.system().then((system) => this.externals.set([...system.callers, ...system.externals]
      .filter((external) => external.ref.kind === 'EXTERNAL').map((external) => external.ref.label)),
      () => this.externals.set([]));
  }
}
