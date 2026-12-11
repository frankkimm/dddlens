import { Injectable, inject } from '@angular/core';
import { Actions, createEffect, ofType } from '@ngrx/effects';
import { map, switchMap } from 'rxjs';
import { OrdersActions } from './orders.actions';
import { OrdersService } from './orders.service';

@Injectable()
export class OrdersEffects {
  private readonly actions$ = inject(Actions);
  private readonly orders = inject(OrdersService);

  loadOrder$ = createEffect(() => this.actions$.pipe(
    ofType(OrdersActions.loadOrder),
    switchMap(({ id }) => this.orders.order(id).pipe(map((order) => OrdersActions.orderLoaded({ order })))),
  ));
}
