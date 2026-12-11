import { Component, inject } from '@angular/core';
import { OrdersService } from './orders.service';

@Component({
  selector: 'shop-orders',
  template: '<ul><li><button (click)="orders.cancel(\'1\')">Cancel</button></li></ul>',
})
export class OrdersPage {
  protected readonly orders = inject(OrdersService);
}
