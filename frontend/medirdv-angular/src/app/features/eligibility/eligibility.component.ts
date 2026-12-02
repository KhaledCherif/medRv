import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { BookingContextService } from '../../core/booking-context.service';
import { EligibilityCheckResult } from '../../core/eligibility-api.models';
import { EligibilityService } from '../../core/eligibility.service';
import { SessionService } from '../../core/session.service';
import { environment } from '../../../environments/environment';

type State = 'missing' | 'signed-out' | 'forbidden' | 'form' | 'loading' | 'result' | 'error';
@Component({ selector: 'app-eligibility', templateUrl: './eligibility.component.html' })
export class EligibilityComponent implements OnInit {
  state: State = 'missing';
  invalidSubmission = false;
  result?: EligibilityCheckResult;
  readonly form = this.fb.nonNullable.group({
    givenName: ['', [Validators.required]], familyName: ['', [Validators.required]],
    memberNumber: ['', [Validators.required]], serviceCode: ['', [Validators.required]],
    serviceDate: ['', [Validators.required]]
  });

  constructor(private readonly fb: FormBuilder, readonly booking: BookingContextService, private readonly session: SessionService, private readonly eligibility: EligibilityService, private readonly router: Router) {}

  ngOnInit(): void {
    if (this.booking.pendingRequest) { this.router.navigate(['/booking/review']); return; }
    const slot = this.booking.slot;
    if (!slot || Date.parse(slot.startAt) <= Date.now()) { this.booking.clear(); this.state = 'missing'; return; }
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    const date = new Date(slot.startAt);
    try {
      if (!slot.timezone && !environment.useMockAppointment) { this.state = 'missing'; return; }
      const parts = new Intl.DateTimeFormat('en-CA', { timeZone: slot.timezone || undefined, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(date);
      const part = (type: string) => parts.find(item => item.type === type)?.value;
      this.form.controls.serviceDate.setValue(`${part('year')}-${part('month')}-${part('day')}`);
    } catch { this.state = 'missing'; return; }
    this.state = 'form';
  }

  submit(): void {
    const slot = this.booking.slot;
    const session = this.session.current;
    if (!slot || !session || this.state === 'loading') return;
    if (Date.parse(slot.startAt) <= Date.now()) { this.booking.clear(); this.state = 'missing'; return; }
    const value = this.form.getRawValue();
    if (this.form.invalid || !value.givenName.trim() || !value.familyName.trim() || !value.memberNumber.trim() || !value.serviceCode.trim()) { this.invalidSubmission = true; this.form.markAllAsTouched(); return; }
    this.invalidSubmission = false;
    this.booking.result = undefined;
    this.booking.proceedDespiteOutcome = undefined;
    this.result = undefined;
    this.state = 'loading';
    this.eligibility.check({ doctorId: slot.doctorId, slotId: slot.slotId, member: { givenName: value.givenName.trim(), familyName: value.familyName.trim(), memberNumber: value.memberNumber.trim() }, serviceCode: value.serviceCode.trim(), serviceDate: value.serviceDate }, session.accessToken).subscribe({
      next: result => {
        if (result.doctorId !== slot.doctorId || result.slotId !== slot.slotId) { this.state = 'error'; return; }
        this.result = result;
        this.booking.result = result;
        this.form.reset();
        this.state = 'result';
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else this.state = 'error';
      }
    });
  }

  continue(): void {
    if (!this.result) return;
    this.booking.proceedDespiteOutcome = this.result.outcome === 'COVERED' ? undefined : true;
    this.router.navigate(['/booking/review']);
  }
  stop(): void { this.booking.clear(); this.form.reset(); this.router.navigate(['/doctors']); }
}
