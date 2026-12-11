import { inject } from '@angular/core';
import { Actions, createEffect, ofType } from '@ngrx/effects';
import { switchMap } from 'rxjs';
import { OrdersApiClient } from '../generated/orders-api.client';
import { placeOrder } from './checkout.actions';

export const placeOrder$ = createEffect(
  (actions$ = inject(Actions), client = inject(OrdersApiClient)) => actions$.pipe(
    ofType(placeOrder),
    switchMap(({ total }) => client.placeOrder({ total })),
  ),
  { functional: true, dispatch: false },
);
