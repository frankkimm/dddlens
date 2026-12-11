import { Component } from '@angular/core';
import { AcmeButton } from '@acme/design-system';

/** The header with a button of the design system, whose code is not part of the project. */
@Component({
  selector: 'shop-header',
  imports: [AcmeButton],
  template: '<header><acme-button label="Cart"></acme-button></header>',
})
export class HeaderComponent {}
