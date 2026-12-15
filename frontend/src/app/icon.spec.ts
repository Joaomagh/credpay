import { TestBed } from '@angular/core/testing';
import { Icon } from './icon';

function render(name: string) {
  const fixture = TestBed.createComponent(Icon);
  fixture.componentRef.setInput('name', name);
  fixture.detectChanges();
  return fixture.nativeElement.querySelector('svg') as SVGSVGElement;
}

describe('Ícones do CredPay', () => {
  it('desenha formas da biblioteca própria, como o círculo do relógio, em traço da cor do texto', () => {
    const svg = render('clock');
    expect(svg.getAttribute('stroke')).toBe('currentColor');
    expect(svg.getAttribute('aria-hidden')).toBe('true');
    const circle = svg.querySelector('circle');
    expect(circle?.namespaceURI).toBe('http://www.w3.org/2000/svg');
    expect(circle?.getAttribute('r')).toBe('9');
  });

  it('desenha o recibo de Cobranças e cai na seta quando o nome não existe', () => {
    expect(render('receipt').querySelectorAll('path').length).toBe(4);
    const fallback = render('inexistente');
    expect(fallback.querySelectorAll('path').length).toBe(2);
    expect(fallback.querySelector('path')?.getAttribute('d')).toBe('M4.5 12h15');
  });
});

describe('Biblioteca de ícones', () => {
  it('usa só formas que o componente sabe desenhar', async () => {
    const { ICONS } = await import('./icon-shapes');
    const types = new Set(Object.values(ICONS).flat().map(shape => shape.type));
    expect(Object.keys(ICONS).length).toBe(17);
    expect([...types].every(type => ['path', 'circle', 'rect'].includes(type))).toBe(true);
  });
});
