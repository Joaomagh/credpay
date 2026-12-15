import { Component, computed, input } from '@angular/core';
import { ICONS, IconShape } from './icon-shapes';

// Biblioteca própria (icons/icons.json): traço 1,7 na grade 24, cor herdada do texto.
@Component({
  selector: 'cp-icon',
  template: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    @for (shape of shapes(); track $index) {
      @switch (shape.type) {
        @case ('circle') { <svg:circle [attr.cx]="shape.cx" [attr.cy]="shape.cy" [attr.r]="shape.r" /> }
        @case ('rect') { <svg:rect [attr.x]="shape.x" [attr.y]="shape.y" [attr.width]="shape.width" [attr.height]="shape.height" [attr.rx]="shape.rx" /> }
        @default { <svg:path [attr.d]="shape.d" /> }
      }
    }
  </svg>`,
  styles: [':host{display:inline-flex;width:1.2em;height:1.2em;flex-shrink:0;vertical-align:middle}svg{width:100%;height:100%}']
})
export class Icon {
  readonly name = input('arrow');
  protected readonly shapes = computed<readonly IconShape[]>(() => ICONS[this.name()] ?? ICONS['arrow']);
}
