import { Component, OnInit, inject, input } from '@angular/core';
import { Store } from '@ngrx/store';
import { OrdersActions } from './orders.actions';

@Component({
  selector: 'shop-order-detail',
  template: '<p>Order</p>',
})
export class OrderDetailPage implements OnInit {
  private readonly store = inject(Store);
  readonly id = input.required<string>();

  ngOnInit(): void {
    this.store.dispatch(OrdersActions.loadOrder({ id: this.id() }));
  }
}
