import { Component } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../../core/auth/auth.service';
import { RegistrationRole } from '../../../core/auth/auth-api.models';
import { ToastService } from '../../../core/toast/toast.service';

@Component({ selector: 'app-registration', templateUrl: './registration.component.html' })
export class RegistrationComponent {
  readonly form = this.formBuilder.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    initialRole: ['PATIENT' as RegistrationRole, Validators.required]
  });
  isSubmitting = false;
  acceptedMessage?: string;

  constructor(private readonly formBuilder: FormBuilder, private readonly auth: AuthService, private readonly toasts: ToastService) {}

  get email() { return this.form.controls.email; }

  submit(): void {
    this.acceptedMessage = undefined;
    this.toasts.dismissKey('registration');
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.isSubmitting = true;
    this.auth.register(this.form.getRawValue()).subscribe({
      next: response => { this.acceptedMessage = response.message; this.isSubmitting = false; },
      error: () => { this.toasts.error('Demande non envoyée', 'Votre demande ne peut pas être traitée pour le moment. Réessayez plus tard.', undefined, 'registration'); this.isSubmitting = false; }
    });
  }
}
