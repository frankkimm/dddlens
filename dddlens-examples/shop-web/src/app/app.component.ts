import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { HeaderComponent } from './header.component';

@Component({
  selector: 'shop-root',
  imports: [RouterOutlet, HeaderComponent],
  template: '<shop-header></shop-header><router-outlet></router-outlet>',
})
export class AppComponent {}
