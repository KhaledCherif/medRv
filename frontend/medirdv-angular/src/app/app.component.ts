import { Component, HostListener } from '@angular/core';
import { Router } from '@angular/router';
import { timeout } from 'rxjs';
import { AuthService } from './core/auth/auth.service';
import { SessionService } from './core/auth/session.service';
import { BookingContextService } from './core/appointments/booking-context.service';
import { ToastService } from './core/toast/toast.service';

@Component({
  selector: 'app-root',
  templateUrl: './app.component.html',
  styleUrls: ['./app.component.css']
})
export class AppComponent {
  isMenuOpen = false;
  isAccountMenuOpen = false;
  loggingOut = false;

  constructor(public readonly router: Router, readonly session: SessionService, private readonly auth: AuthService, private readonly booking: BookingContextService, private readonly toasts: ToastService) {}

  logout(): void {
    const current = this.session.current;
    if (!current || this.loggingOut) return;
    this.loggingOut = true;
    this.auth.logout(current.accessToken).pipe(timeout(8000)).subscribe({
      next: () => this.finishLogout(current.accessToken, false),
      error: () => this.finishLogout(current.accessToken, true)
    });
  }

  private finishLogout(token: string, uncertain: boolean): void {
    this.loggingOut = false;
    if (this.session.current?.accessToken !== token) return;
    this.session.clear(); this.booking.clear(); this.closeMenu(); this.toasts.clear();
    if (uncertain) this.toasts.uncertain('Déconnexion à vérifier', 'La session locale est fermée, mais la déconnexion du serveur n’a pas pu être vérifiée.');
    void this.router.navigateByUrl('/login');
  }

  closeMenu(): void {
    this.isMenuOpen = false;
    this.isAccountMenuOpen = false;
  }

  @HostListener('document:click')
  closeAccountMenu(): void { this.isAccountMenuOpen = false; }

  @HostListener('document:keydown.escape', ['$event'])
  onEscape(event: Event): void {
    if (!this.isAccountMenuOpen) return;
    const container = event.target instanceof Element ? event.target.closest('.account-menu') : null;
    this.isAccountMenuOpen = false;
    container?.querySelector<HTMLButtonElement>('button')?.focus();
  }
}
