import { createActionGroup, emptyProps, props } from '@ngrx/store';
import { Order } from './order';

export const OrdersActions = createActionGroup({
  source: 'Orders',
  events: {
    'Load Order': props<{ id: string }>(),
    'Order Loaded': props<{ order: Order }>(),
    'Clear': emptyProps(),
  },
});
