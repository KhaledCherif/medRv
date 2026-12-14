import { ChangeDetectorRef, Component, ElementRef, OnDestroy } from '@angular/core';
import { NavigationStart, Router } from '@angular/router';
import { Subscription, filter } from 'rxjs';
import { Toast, ToastService } from '../../../core/toast/toast.service';

/** The one toast stack of the app. Lives in the shell; pages talk to ToastService. */
@Component({ selector: 'app-toasts', templateUrl: './toasts.component.html' })
export class ToastsComponent implements OnDestroy {
  private readonly navigation: Subscription;
  /** A success toast keeps its timer paused while it is hovered OR holds focus. */
  private readonly hovered = new Set<number>();
  private readonly focused = new Set<number>();
  /** Where focus came from before it entered the stack, to give it back when the last toast closes. */
  private returnFocus?: HTMLElement;

  constructor(readonly toasts: ToastService, router: Router, private readonly host: ElementRef<HTMLElement>, private readonly changes: ChangeDetectorRef) {
    this.navigation = router.events.pipe(filter(event => event instanceof NavigationStart)).subscribe(() => this.toasts.dropActionable());
  }

  get urgent(): Toast[] { return this.toasts.toasts.filter(toast => toast.kind !== 'success'); }
  get calm(): Toast[] { return this.toasts.toasts.filter(toast => toast.kind === 'success'); }
  trackById(_: number, toast: Toast): number { return toast.id; }

  pointerIn(toast: Toast): void { this.hovered.add(toast.id); this.toasts.pause(toast.id); }
  pointerOut(toast: Toast): void { this.hovered.delete(toast.id); this.settle(toast.id); }

  focusIn(toast: Toast, event: FocusEvent): void {
    this.focused.add(toast.id);
    this.toasts.pause(toast.id);
    const from = event.relatedTarget;
    if (from instanceof HTMLElement && !this.host.nativeElement.contains(from)) this.returnFocus = from;
  }

  focusOut(toast: Toast, event: FocusEvent): void {
    const card = event.currentTarget, to = event.relatedTarget;
    if (card instanceof HTMLElement && to instanceof Node && card.contains(to)) return;
    this.focused.delete(toast.id);
    this.settle(toast.id);
  }

  close(toast: Toast): void { this.keepFocus(toast, () => this.toasts.dismiss(toast.id)); }
  act(toast: Toast): void { this.keepFocus(toast, () => this.toasts.runAction(toast)); }

  ngOnDestroy(): void { this.navigation.unsubscribe(); }

  private settle(id: number): void { if (!this.hovered.has(id) && !this.focused.has(id)) this.toasts.resume(id); }

  /** Removing the focused toast would drop focus to <body>; move it to the next toast, or back where it came from. */
  private keepFocus(toast: Toast, remove: () => void): void {
    const root = this.host.nativeElement;
    const hadFocus = root.contains(document.activeElement);
    const before = this.closeButtons();
    const index = before.findIndex(button => button.closest('[data-toast-id]')?.getAttribute('data-toast-id') === String(toast.id));
    this.hovered.delete(toast.id); this.focused.delete(toast.id);
    remove();
    if (!hadFocus) return;
    this.changes.detectChanges();
    const after = this.closeButtons();
    if (after.length) after[Math.min(Math.max(index, 0), after.length - 1)].focus();
    else if (this.returnFocus?.isConnected) this.returnFocus.focus();
  }

  private closeButtons(): HTMLButtonElement[] {
    return Array.from(this.host.nativeElement.querySelectorAll<HTMLButtonElement>('button[aria-label="Fermer la notification"]'));
  }
}
