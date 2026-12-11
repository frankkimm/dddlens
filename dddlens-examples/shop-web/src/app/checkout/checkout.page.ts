import { Component, inject } from '@angular/core';
import { Store } from '@ngrx/store';
import { PaymentsStore } from '../payments/payments.store';
import { placeOrder } from './checkout.actions';

@Component({
  selector: 'shop-checkout',
  template: '<button (click)="submit()">Buy</button>',
})
export class CheckoutPage {
  private readonly store = inject(Store);
  private readonly payments = inject(PaymentsStore);

  submit(): void {
    this.store.dispatch(placeOrder({ total: 42 }));
    this.payments.pay(42);
  }
}
