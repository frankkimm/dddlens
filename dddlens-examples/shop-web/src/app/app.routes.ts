import { Routes } from '@angular/router';
import { OrdersPage } from './orders/orders.page';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'orders' },
  { path: 'orders', component: OrdersPage },
  { path: 'orders/:id', loadComponent: () => import('./orders/order-detail.page').then((m) => m.OrderDetailPage) },
  { path: 'checkout', loadChildren: () => import('./checkout/checkout.routes').then((m) => m.CHECKOUT_ROUTES) },
];
