import { Component } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth.service';

@Component({ selector: 'app-magic-link-login', templateUrl: './magic-link-login.component.html' })
export class MagicLinkLoginComponent {
  readonly form = this.formBuilder.nonNullable.group({ email: ['', [Validators.required, Validators.email]] });
  isSubmitting = false;
  errorMessage?: string;
  acceptedMessage?: string;

  constructor(private readonly formBuilder: FormBuilder, private readonly auth: AuthService) {}

  get email() { return this.form.controls.email; }

  submit(): void {
    this.errorMessage = undefined;
    this.acceptedMessage = undefined;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.isSubmitting = true;
    this.auth.requestMagicLink(this.form.getRawValue()).subscribe({
      next: response => { this.acceptedMessage = response.message; this.isSubmitting = false; },
      error: error => {
        this.errorMessage = error?.status === 429
          ? 'Trop de demandes ont été envoyées. Veuillez patienter avant de réessayer.'
          : 'Votre demande ne peut pas être traitée pour le moment. Veuillez réessayer plus tard.';
        this.isSubmitting = false;
      }
    });
  }
}
