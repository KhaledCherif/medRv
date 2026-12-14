import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { ToastService } from '../../../core/toast/toast.service';
import { RegistrationComponent } from './registration.component';

describe('RegistrationComponent', () => {
  let fixture: ComponentFixture<RegistrationComponent>;
  let component: RegistrationComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({
      declarations: [RegistrationComponent],
      imports: [HttpClientTestingModule, ReactiveFormsModule, RouterTestingModule]
    });
    fixture = TestBed.createComponent(RegistrationComponent);
    component = fixture.componentInstance;
  });

  it('marks the email field as touched when submitting an invalid form', () => {
    component.submit();

    expect(component.email.touched).toBeTrue();
    expect(component.email.hasError('required')).toBeTrue();
  });

  it('shows the accepted state after a valid registration', fakeAsync(() => {
    component.form.setValue({ email: 'patient@example.test', initialRole: 'PATIENT' });

    component.submit();
    tick(650);

    expect(component.acceptedMessage).toBeTruthy();
    expect(component.isSubmitting).toBeFalse();
  }));

  it('reports a failed request as an error toast', () => {
    spyOn(TestBed.inject(AuthService), 'register').and.returnValue(throwError(() => new Error('down')));
    const toasts = TestBed.inject(ToastService);
    component.form.setValue({ email: 'patient@example.test', initialRole: 'PATIENT' });
    component.submit();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Demande non envoyée', detail: 'Votre demande ne peut pas être traitée pour le moment. Réessayez plus tard.' }));
    expect(component.isSubmitting).toBeFalse();
    toasts.dismiss(toasts.toasts[0].id);
  });

  it('closes the failure toast when the person sends the request again', () => {
    spyOn(TestBed.inject(AuthService), 'register').and.returnValues(throwError(() => new Error('down')), of({ message: 'Demande reçue.' }) as unknown as ReturnType<AuthService['register']>);
    const toasts = TestBed.inject(ToastService);
    component.form.setValue({ email: 'patient@example.test', initialRole: 'PATIENT' });
    component.submit();
    expect(toasts.toasts.length).toBe(1);
    component.submit();
    expect(component.acceptedMessage).toBe('Demande reçue.');
    expect(toasts.toasts.length).toBe(0);
  });
});
