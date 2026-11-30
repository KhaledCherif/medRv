import { Component, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { SessionService } from '../../core/session.service';
import { MagicLinkConsumeResponse } from '../../core/auth-api.models';
import { BookingContextService } from '../../core/booking-context.service';
import { PatientProfileService } from '../../core/patient-profile.service';
import { HttpErrorResponse } from '@angular/common/http';

type CallbackState = 'loading' | 'success' | 'mfa' | 'error';

@Component({ selector: 'app-magic-link-callback', templateUrl: './magic-link-callback.component.html' })
export class MagicLinkCallbackComponent implements OnInit {
  state: CallbackState = 'loading';
  errorMessage?: string;
  profileState: 'loading' | 'existing' | 'missing' | 'error' = 'loading';

  constructor(private readonly route: ActivatedRoute, private readonly auth: AuthService, private readonly session: SessionService, readonly booking: BookingContextService, private readonly profiles: PatientProfileService) {}

  get isPatient(): boolean { return this.session.current?.roles.includes('PATIENT') ?? false; }
  get isDoctor(): boolean { return this.session.current?.roles.includes('DOCTOR') ?? false; }

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (!token) {
      this.state = 'error';
      this.errorMessage = 'Ce lien de connexion est incomplet. Demandez un nouveau lien.';
      return;
    }
    this.auth.consumeMagicLink(token).subscribe({
      next: response => this.handleResponse(response),
      error: () => { this.state = 'error'; this.errorMessage = 'Ce lien est invalide, expiré ou ne peut pas être utilisé. Demandez un nouveau lien.'; }
    });
  }

  private handleResponse(response: MagicLinkConsumeResponse): void {
    if ('mfaRequired' in response) { this.state = 'mfa'; return; }
    this.session.start(response);
    this.state = 'success';
    if (this.isPatient) this.checkProfile();
  }

  checkProfile(): void {
    const session = this.session.current;
    if (!session) return;
    this.profileState = 'loading';
    this.profiles.get(session).subscribe({
      next: () => { this.profileState = 'existing'; },
      error: (error: HttpErrorResponse) => {
        if (error.status === 404) this.profileState = 'missing';
        else if (error.status === 401) { this.session.clear(); this.state = 'error'; this.errorMessage = 'Votre session a expiré. Demandez un nouveau lien.'; }
        else this.profileState = 'error';
      }
    });
  }
}
