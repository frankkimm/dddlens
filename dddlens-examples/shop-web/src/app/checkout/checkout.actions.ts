import { createAction, props } from '@ngrx/store';

export const placeOrder = createAction('[Checkout] Place Order', props<{ total: number }>());
