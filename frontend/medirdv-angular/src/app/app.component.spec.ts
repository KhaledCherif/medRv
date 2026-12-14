import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { AppComponent } from './app.component';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { AuthService } from './core/auth/auth.service';
import { SessionService } from './core/auth/session.service';
import { ToastService } from './core/toast/toast.service';
import { ToastsComponent } from './features/shared/toasts/toasts.component';

describe('AppComponent', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [RouterTestingModule, HttpClientTestingModule],
    declarations: [AppComponent, ToastsComponent]
  }));

  it('hosts the toast stack', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('app-toasts [data-testid="toasts-assertive"]')).toBeTruthy();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should start with the mobile menu closed', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    expect(app.isMenuOpen).toBeFalse();
  });

  it('links the footer to home sections from any page', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const footer = (fixture.nativeElement as HTMLElement).querySelector('footer')!;
    expect(footer.querySelector('a[href="/#rendez-vous"]')).toBeTruthy();
    expect(footer.querySelector('a[href="/#gagner-du-temps"]')).toBeTruthy();
  });

  it('hides the home-section and sign-in footer links once signed in', () => {
    const session = TestBed.inject(SessionService);
    session.start({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: ['PATIENT'] });
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const footer = (fixture.nativeElement as HTMLElement).querySelector('footer')!;
    expect(footer.querySelector('a[href="/#rendez-vous"]')).toBeNull();
    expect(footer.querySelector('a[href="/#gagner-du-temps"]')).toBeNull();
    expect(footer.querySelector('a[href="/login"]')).toBeNull();
    expect(footer.querySelector('a[href="/"]')).toBeTruthy();
    session.clear();
  });

  for (const [role, path] of [['PATIENT', '/patient/profile'], ['DOCTOR', '/doctor/profile']] as const) {
    it(`opens account settings with the ${role.toLowerCase()} profile and MFA links`, () => {
      const session = TestBed.inject(SessionService);
      session.start({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: [role] });
      const fixture = TestBed.createComponent(AppComponent);
      fixture.detectChanges();
      const root = fixture.nativeElement as HTMLElement;
      const button = root.querySelector<HTMLButtonElement>('button[aria-label="Mon compte"]')!;
      expect(button.getAttribute('aria-expanded')).toBe('false');
      button.click(); fixture.detectChanges();
      expect(button.getAttribute('aria-expanded')).toBe('true');
      expect(root.querySelector(`a[href="${path}"]`)).toBeTruthy();
      expect(root.querySelector('a[href="/account/security"]')).toBeTruthy();
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' })); fixture.detectChanges();
      expect(button.getAttribute('aria-expanded')).toBe('false');
      session.clear();
    });
  }
  it('clears the local session when server logout fails', () => {
    const app = TestBed.createComponent(AppComponent).componentInstance, auth = TestBed.inject(AuthService), session = TestBed.inject(SessionService);
    spyOn(app.router, 'navigateByUrl').and.resolveTo(true);
    Object.defineProperty(auth, 'useMockData', { value: false });
    session.start({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: ['DOCTOR'] });
    TestBed.inject(ToastService).error('Cette demande a changé');
    app.logout(); const req = TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/logout');
    expect(req.request.headers.get('Authorization')).toBe('Bearer token'); req.flush({}, { status: 503, statusText: 'Unavailable' });
    expect(session.current).toBeUndefined();
    expect(TestBed.inject(ToastService).toasts.length).withContext('only the logout warning is left for the next person').toBe(1);
    const toast = TestBed.inject(ToastService).toasts[0];
    expect(toast.kind).toBe('uncertain');
    expect(toast.detail).toContain('déconnexion du serveur');
    TestBed.inject(ToastService).dismiss(toast.id);
  });

  it('leaves no toast behind after a clean logout', () => {
    const app = TestBed.createComponent(AppComponent).componentInstance, auth = TestBed.inject(AuthService), session = TestBed.inject(SessionService);
    spyOn(app.router, 'navigateByUrl').and.resolveTo(true);
    Object.defineProperty(auth, 'useMockData', { value: false });
    session.start({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: ['PATIENT'] });
    TestBed.inject(ToastService).error('Configuration indisponible');
    app.logout(); TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/logout').flush({});
    expect(TestBed.inject(ToastService).toasts.length).toBe(0);
  });
});
