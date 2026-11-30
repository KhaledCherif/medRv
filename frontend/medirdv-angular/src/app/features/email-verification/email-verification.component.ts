import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../core/auth.service';

type VerificationState = 'loading' | 'success' | 'invalid' | 'error';

@Component({ selector: 'app-email-verification', templateUrl: './email-verification.component.html' })
export class EmailVerificationComponent implements OnInit {
  state: VerificationState = 'loading';

  constructor(private readonly route: ActivatedRoute, private readonly location: Location, private readonly auth: AuthService) {}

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
