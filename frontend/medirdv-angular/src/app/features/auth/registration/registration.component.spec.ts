import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';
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
});
