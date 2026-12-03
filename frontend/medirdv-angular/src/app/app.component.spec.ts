import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { AppComponent } from './app.component';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { AuthService } from './core/auth/auth.service';
import { SessionService } from './core/auth/session.service';

describe('AppComponent', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [RouterTestingModule, HttpClientTestingModule],
    declarations: [AppComponent]
  }));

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

  it('should render the landing-page heading', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('Prenez soin de');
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
    app.logout(); const req = TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/logout');
    expect(req.request.headers.get('Authorization')).toBe('Bearer token'); req.flush({}, { status: 503, statusText: 'Unavailable' });
    expect(session.current).toBeUndefined(); expect(app.logoutWarning).toBeTruthy();
  });
});
