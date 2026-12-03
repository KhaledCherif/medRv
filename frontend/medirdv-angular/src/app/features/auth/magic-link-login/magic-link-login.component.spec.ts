import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';
import { MagicLinkLoginComponent } from './magic-link-login.component';
import { AuthService } from '../../../core/auth/auth.service';
import { throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';

describe('MagicLinkLoginComponent', () => {
  let fixture: ComponentFixture<MagicLinkLoginComponent>;
  let component: MagicLinkLoginComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [MagicLinkLoginComponent], imports: [HttpClientTestingModule, ReactiveFormsModule, RouterTestingModule] });
    fixture = TestBed.createComponent(MagicLinkLoginComponent);
    component = fixture.componentInstance;
  });

  it('marks an empty email field as touched', () => {
    component.submit();
    expect(component.email.touched).toBeTrue();
    expect(component.email.hasError('required')).toBeTrue();
  });

  it('shows an accepted response after requesting a link', fakeAsync(() => {
    component.form.setValue({ email: 'user@example.test' });
    component.submit();
    tick(650);
    expect(component.acceptedMessage).toBeTruthy();
  }));

  it('offers registration only for the contract-defined unknown-account error', () => {
    component.form.setValue({ email: 'unknown@example.test' });
    component.submit();
    expect(component.accountNotFound).toBeTrue();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid="unknown-account"] a')?.getAttribute('href')).toBe('/register');
  });

  it('does not treat other 404 responses as an unknown account', () => {
    spyOn(TestBed.inject(AuthService), 'requestMagicLink').and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.form.setValue({ email: 'user@example.test' });
    component.submit();
    expect(component.accountNotFound).toBeFalse();
    expect(component.errorMessage).toBeTruthy();
  });
});
