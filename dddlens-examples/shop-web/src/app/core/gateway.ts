import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

/** Own wrapper of the requests; the workspace names it, so that its callers count as calls of interfaces. */
@Injectable({ providedIn: 'root' })
export class Gateway {
  private readonly http = inject(HttpClient);

  send(verb: string, url: string) {
    return this.http.request(verb, url);
  }
}
