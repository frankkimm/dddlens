import { describe, expect, it } from 'vitest';
import { routeOf } from './core/routes';

describe('routeOf', () => {
  it('leads every kind of element to its view', () => {
    expect(routeOf({ kind: 'APPLICATION', application: 'shop', id: 'shop', label: 'shop' })).toEqual(['/app', 'shop']);
    expect(routeOf({ kind: 'TYPE', application: 'shop', id: 'com.example.Order', label: 'Order' }))
      .toEqual(['/app', 'shop', 'type', 'com.example.Order']);
    expect(routeOf({ kind: 'USE_CASE', application: 'shop', id: 'com.example.PlaceOrderUseCase', label: 'PlaceOrder' }))
      .toEqual(['/app', 'shop', 'usecase', 'com.example.PlaceOrderUseCase']);
    expect(routeOf({ kind: 'PART', application: 'shop', id: 'Ordering', label: 'Ordering' }))
      .toEqual(['/app', 'shop', 'part', 'Ordering']);
    expect(routeOf({ kind: 'TABLE', application: null, id: 'orders', label: 'orders' })).toEqual(['/reach', 'table', 'orders']);
    expect(routeOf({ kind: 'CHANNEL', application: null, id: 'orders.placed', label: 'orders.placed' }))
      .toEqual(['/reach', 'channel', 'orders.placed']);
    expect(routeOf({ kind: 'EXTERNAL', application: null, id: 'bank', label: 'bank' })).toEqual(['/reach', 'external', 'bank']);
    expect(routeOf({ kind: 'INTERFACE', application: 'shop', id: 'com.example.OrdersApi', label: 'OrdersApi' }))
      .toEqual(['/app', 'shop', 'interface', 'com.example.OrdersApi']);
    expect(routeOf({ kind: 'SYSTEM', application: null, id: 'system', label: 'System' })).toEqual(['/system']);
  });
});
