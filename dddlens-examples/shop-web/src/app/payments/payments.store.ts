import { HttpClient } from '@angular/common/http';
import { inject } from '@angular/core';
import { signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { pipe, switchMap } from 'rxjs';
import { environment } from '../../environments/environment';

export const PaymentsStore = signalStore(
  { providedIn: 'root' },
  withState({ paid: false }),
  withMethods((store, http = inject(HttpClient)) => ({
    pay: rxMethod<number>(pipe(switchMap((amount) => http.post(`${environment.payments}/payments`, { amount })))),
  })),
);
