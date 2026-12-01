import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { AppComponent } from './app.component';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { AuthService } from './core/auth.service';
import { SessionService } from './core/session.service';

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
