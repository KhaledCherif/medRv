import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

type VerificationState = 'loading' | 'success' | 'invalid' | 'error';

@Component({ selector: 'app-email-verification', templateUrl: './email-verification.component.html' })
export class EmailVerificationComponent implements OnInit {
  state: VerificationState = 'loading';
  readonly resendForm = this.formBuilder.nonNullable.group({ email: ['', [Validators.required, Validators.email]] });
  resendState: 'idle' | 'loading' | 'success' | 'error' = 'idle';

  constructor(private readonly route: ActivatedRoute, private readonly location: Location, private readonly auth: AuthService, private readonly formBuilder: FormBuilder) {}

  resend(): void {
    if (this.resendForm.invalid) { this.resendForm.markAllAsTouched(); return; }
    if (this.resendState === 'loading') return;
    this.resendState = 'loading';
    this.auth.resendVerification(this.resendForm.controls.email.value.trim()).subscribe({
      next: () => { this.resendState = 'success'; },
      error: () => { this.resendState = 'error'; }
    });
  }

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (!token) { this.state = 'invalid'; return; }
    this.location.replaceState('/auth/verify-email');
    this.auth.verifyEmail(token).subscribe({
      next: () => { this.state = 'success'; },
      error: (error: HttpErrorResponse) => { this.state = error.status === 400 ? 'invalid' : 'error'; }
    });
  }
}
