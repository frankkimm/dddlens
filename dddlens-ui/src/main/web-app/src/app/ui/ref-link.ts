import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ElementRef } from '../core/api/types';
import { routeOf } from '../core/routes';
import { MarkTag } from './mark';

/** Link to the view of an element; every element shown can be clicked; in a comparison with its mark. */
@Component({
  selector: 'dl-ref',
  imports: [RouterLink, MarkTag],
  template: `<a [routerLink]="link()" [queryParams]="query()" [attr.title]="ref().id">{{ text() }}</a><dl-mark [ref]="ref()" />`,
})
export class RefLink {
  readonly ref = input.required<ElementRef>();
  /** Text instead of the label of the element. */
  readonly label = input<string>();
  /** Application the user came from, for the way back after a step sideways. */
  readonly from = input<string>();

  protected readonly link = computed(() => routeOf(this.ref()));
  protected readonly text = computed(() => this.label() ?? this.ref().label);
  protected readonly query = computed(() => (this.from() ? { from: this.from() } : {}));
}
