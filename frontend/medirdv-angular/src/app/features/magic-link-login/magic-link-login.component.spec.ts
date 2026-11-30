import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';
import { MagicLinkLoginComponent } from './magic-link-login.component';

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

  it('shows a generic accepted response after requesting a link', fakeAsync(() => {
    component.form.setValue({ email: 'user@example.test' });
    component.submit();
    tick(650);
    expect(component.acceptedMessage).toBeTruthy();
  }));
});
