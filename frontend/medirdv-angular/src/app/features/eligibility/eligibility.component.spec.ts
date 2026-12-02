import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { BookingContextService } from '../../core/booking-context.service';
import { EligibilityCheckResult } from '../../core/eligibility-api.models';
import { EligibilityService } from '../../core/eligibility.service';
import { SessionService } from '../../core/session.service';
import { EligibilityComponent } from './eligibility.component';

describe('EligibilityComponent', () => {
  let component: EligibilityComponent;
  let booking: BookingContextService;
  let service: jasmine.SpyObj<EligibilityService>;
  let result: EligibilityCheckResult;

  beforeEach(() => {
    booking = new BookingContextService();
    booking.selectSlot({ slotId: 'slot', doctorId: 'doctor', status: 'FREE', startAt: new Date(Date.now() + 86400000).toISOString(), endAt: new Date(Date.now() + 88200000).toISOString() });
    const session = new SessionService();
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    service = jasmine.createSpyObj<EligibilityService>('EligibilityService', ['check']);
    result = { eligibilityCheckId: 'check', doctorId: 'doctor', slotId: 'slot', outcome: 'NOT_COVERED', checkedAt: new Date().toISOString(), decisionRequired: true };
    service.check.and.returnValue(of(result));
    component = new EligibilityComponent(new FormBuilder(), booking, session, service, jasmine.createSpyObj<Router>('Router', ['navigate']));
    component.ngOnInit();
    component.form.patchValue({ givenName: 'Test', familyName: 'Patient', memberNumber: 'synthetic', serviceCode: 'demo' });
  });

  it('requires an explicit decision before continuing without coverage', () => {
    component.submit();
    expect(component.state).toBe('result');
    expect(booking.proceedDespiteOutcome).toBeUndefined();
    component.continue();
    expect(booking.proceedDespiteOutcome).toBeTrue();
    expect(booking.result).toEqual(result);
  });

  it('distinguishes request failures from an unavailable outcome', () => {
    service.check.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.submit();
    expect(component.state).toBe('error');
    expect(booking.result).toBeUndefined();
  });

  it('allows an explicit choice on an unavailable result and clears context on stop', () => {
    result.outcome = 'SERVICE_UNAVAILABLE';
    component.submit();
    expect(component.state).toBe('result');
    component.stop();
    expect(booking.slot).toBeUndefined();
    expect(booking.result).toBeUndefined();
  });

  it('does not submit incomplete member information', () => {
    component.form.patchValue({ memberNumber: '   ' });
    component.submit();
    expect(component.invalidSubmission).toBeTrue();
    expect(service.check).not.toHaveBeenCalled();
  });

  it('uses the schedule timezone for the service date across midnight', () => {
    const start = new Date(Date.now() + 4 * 86400000);
    start.setUTCHours(23, 30, 0, 0);
    booking.selectSlot({ slotId: 'slot', doctorId: 'doctor', status: 'FREE', startAt: start.toISOString(), endAt: new Date(start.getTime() + 1800000).toISOString(), timezone: 'Europe/Paris' });
    component.ngOnInit();
    const next = new Date(start.getTime() + 86400000).toISOString().slice(0, 10);
    expect(component.form.controls.serviceDate.value).toBe(next);
  });
});
