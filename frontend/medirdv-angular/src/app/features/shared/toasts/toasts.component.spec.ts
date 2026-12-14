import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NavigationStart, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { ToastService } from '../../../core/toast/toast.service';
import { ToastsComponent } from './toasts.component';

describe('ToastsComponent', () => {
  let toasts: ToastService;
  let events: Subject<unknown>;

  function render(): HTMLElement {
    const fixture = TestBed.createComponent(ToastsComponent);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    (root as HTMLElement & { refresh: () => void }).refresh = () => fixture.detectChanges();
    return root;
  }
  const refresh = (root: HTMLElement) => (root as HTMLElement & { refresh: () => void }).refresh();

  beforeEach(() => {
    events = new Subject();
    TestBed.configureTestingModule({ declarations: [ToastsComponent], providers: [{ provide: Router, useValue: { events } }] });
    toasts = TestBed.inject(ToastService);
  });

  afterEach(() => toasts.toasts.forEach(toast => toasts.dismiss(toast.id)));

  it('renders both live regions empty before any toast', () => {
    const root = render();
    expect(root.querySelector('[data-testid="toasts-assertive"]')?.getAttribute('aria-live')).toBe('assertive');
    expect(root.querySelector('[data-testid="toasts-polite"]')?.getAttribute('aria-live')).toBe('polite');
    expect(root.querySelectorAll('[data-testid="toast"]').length).toBe(0);
  });

  it('puts success in the polite list and failures in the assertive list', () => {
    const root = render();
    toasts.success('Enregistré'); toasts.error('Refusé'); toasts.uncertain('À vérifier');
    refresh(root);
    expect(root.querySelector('[data-testid="toasts-polite"]')?.textContent).toContain('Enregistré');
    const assertive = root.querySelector('[data-testid="toasts-assertive"]')?.textContent ?? '';
    expect(assertive).toContain('Refusé');
    expect(assertive).toContain('À vérifier');
    expect(assertive).not.toContain('Enregistré');
  });

  it('shows title and detail', () => {
    const root = render();
    toasts.error('Demande non envoyée', 'Réessayez plus tard.');
    refresh(root);
    const toast = root.querySelector('[data-testid="toast"]')!;
    expect(toast.textContent).toContain('Demande non envoyée');
    expect(toast.textContent).toContain('Réessayez plus tard.');
  });

  it('close button dismisses the toast', () => {
    const root = render();
    toasts.error('Refusé');
    refresh(root);
    const close = root.querySelector<HTMLButtonElement>('button[aria-label="Fermer la notification"]')!;
    expect(close.className).toContain('h-11');
    close.click(); refresh(root);
    expect(toasts.toasts.length).toBe(0);
    expect(root.querySelectorAll('[data-testid="toast"]').length).toBe(0);
  });

  it('action button runs the action and closes the toast', () => {
    const root = render();
    const run = jasmine.createSpy('run');
    toasts.error('Refusé', undefined, { label: 'Réessayer', run });
    refresh(root);
    const action = Array.from(root.querySelectorAll('button')).find(button => button.textContent?.trim() === 'Réessayer')!;
    action.click();
    expect(run).toHaveBeenCalledTimes(1);
    expect(toasts.toasts.length).toBe(0);
  });

  it('hovering keeps a success toast open and leaving lets it close', fakeAsync(() => {
    const root = render();
    toasts.success('Enregistré');
    refresh(root);
    const toast = root.querySelector('[data-testid="toast"]')!;
    tick(3000);
    toast.dispatchEvent(new Event('mouseenter'));
    tick(10000);
    expect(toasts.toasts.length).toBe(1);
    toast.dispatchEvent(new Event('mouseleave'));
    tick(3000);
    expect(toasts.toasts.length).toBe(0);
  }));

  it('spaces the two lists only when both hold toasts', () => {
    const root = render();
    const polite = () => root.querySelector('[data-testid="toasts-polite"]')!;
    toasts.success('Enregistré');
    refresh(root);
    expect(polite().classList).not.toContain('mt-3');
    toasts.error('Refusé');
    refresh(root);
    expect(polite().classList).toContain('mt-3');
    expect(root.firstElementChild?.classList).not.toContain('gap-3');
  });

  it('is a named landmark only while it shows toasts', () => {
    const root = render();
    const stack = root.firstElementChild!;
    expect(stack.getAttribute('role')).toBeNull();
    toasts.error('Refusé');
    refresh(root);
    expect(stack.getAttribute('role')).toBe('region');
    expect(stack.getAttribute('aria-label')).toBe('Messages récents');
  });

  it('stays open while focus is inside even after the pointer leaves', fakeAsync(() => {
    const root = render();
    toasts.success('Enregistré');
    refresh(root);
    const toast = root.querySelector('[data-testid="toast"]')!;
    toast.dispatchEvent(new Event('mouseenter'));
    toast.dispatchEvent(new FocusEvent('focusin'));
    toast.dispatchEvent(new Event('mouseleave'));
    tick(7000);
    expect(toasts.toasts.length).toBe(1);
    toast.dispatchEvent(new FocusEvent('focusout'));
    tick(6000);
    expect(toasts.toasts.length).toBe(0);
  }));

  it('keeps focus in the stack, or returns it, when a focused toast closes', () => {
    const outside = document.createElement('button');
    document.body.appendChild(outside);
    const fixture = TestBed.createComponent(ToastsComponent);
    document.body.appendChild(fixture.nativeElement);
    toasts.error('Premier'); toasts.error('Second');
    fixture.detectChanges();
    const closes = () => Array.from((fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button[aria-label="Fermer la notification"]'));
    closes()[0].dispatchEvent(new FocusEvent('focusin', { bubbles: true, relatedTarget: outside }));
    closes()[0].focus();
    closes()[0].click(); fixture.detectChanges();
    expect(document.activeElement).toBe(closes()[0]);
    expect(closes()[0].closest('[data-testid="toast"]')?.textContent).toContain('Second');
    closes()[0].click(); fixture.detectChanges();
    expect(document.activeElement).toBe(outside);
    outside.remove(); (fixture.nativeElement as HTMLElement).remove();
  });

  it('drops toasts with actions when navigation starts', () => {
    render();
    spyOn(toasts, 'dropActionable');
    events.next(new NavigationStart(1, '/ailleurs'));
    expect(toasts.dropActionable).toHaveBeenCalled();
  });
});
