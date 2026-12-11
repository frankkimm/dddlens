import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { environment } from '../../environments/environment';
import { Gateway } from '../core/gateway';
import { Order } from './order';

@Injectable({ providedIn: 'root' })
export class OrdersService {
  private readonly http = inject(HttpClient);
  private readonly gateway = inject(Gateway);
  private readonly base = `${environment.orders}/orders`;

  order(id: string) {
    return this.read<Order>(`${this.base}/${encodeURIComponent(id)}`);
  }

  /** Cancelling has no endpoint in the order service: a finding. */
  cancel(id: string) {
    return this.gateway.send('DELETE', `${this.base}/${id}`);
  }

  private read<T>(url: string) {
    return this.http.get<T>(url);
  }
}
