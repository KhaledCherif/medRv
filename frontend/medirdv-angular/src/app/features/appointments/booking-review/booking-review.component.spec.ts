import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { BOOKING_STORAGE_KEY, BookingContextService } from '../../../core/appointments/booking-context.service';
import { SessionService } from '../../../core/auth/session.service';
import { BookingReviewComponent } from './booking-review.component';

describe('BookingReviewComponent', () => {
  let component: BookingReviewComponent;
  let booking: BookingContextService;
  let service: jasmine.SpyObj<AppointmentService>;
  let router: jasmine.SpyObj<Router>;
  let appointment: Appointment;

  afterEach(() => { component.ngOnDestroy(); sessionStorage.removeItem(BOOKING_STORAGE_KEY); });

  beforeEach(() => {
    sessionStorage.removeItem(BOOKING_STORAGE_KEY);
    booking = new BookingContextService();
    const startAt = new Date(Date.now() + 86400000).toISOString();
    booking.selectSlot({ slotId: 'slot', doctorId: 'doctor', startAt, endAt: startAt, status: 'FREE' });
    booking.result = { eligibilityCheckId: 'check', doctorId: 'doctor', slotId: 'slot', outcome: 'NOT_COVERED', checkedAt: new Date().toISOString(), decisionRequired: true };
    booking.proceedDespiteOutcome = true;
    const session = new SessionService();
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    service = jasmine.createSpyObj<AppointmentService>('AppointmentService', ['requestBooking']);
    appointment = { appointmentId: 'appointment', patientId: 'patient', doctorId: 'doctor', slotId: 'slot', startAt, requestedAt: new Date().toISOString(), status: 'PENDING_CONFIRMATION' };
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    component = new BookingReviewComponent(booking, session, service, router);
    component.ngOnInit();
  });

  it('shows an expired check as its own state and keeps the slot for a new check', () => {
    booking.result = { ...booking.result!, decisionExpiresAt: new Date(Date.now() - 1000).toISOString() };
    component.ngOnInit();
    expect(component.state).toBe('expired');
    component.submit();
    expect(service.requestBooking).not.toHaveBeenCalled();
    component.recheckInsurance();
    expect(booking.slot?.slotId).toBe('slot');
    expect(booking.result).toBeUndefined();
    expect(router.navigate).toHaveBeenCalledWith(['/booking/eligibility']);
  });

  it('keeps the request and its key across a reload of the page', () => {
    service.requestBooking.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    component.submit();
    const key = booking.pendingRequest!.key;
    const restored = new BookingContextService();
    expect(restored.pendingRequest?.key).toBe(key);
    expect(restored.slot?.slotId).toBe('slot');
    expect(restored.lastFailure).toBe(0);
  });

  it('treats a request interrupted mid-flight as uncertain after a reload', () => {
    service.requestBooking.and.returnValue(new Subject<Appointment>());
    component.submit();
    expect(new BookingContextService().lastFailure).toBe(0);
  });

  it('does not offer a blind retry when the response does not match the request', () => {
    service.requestBooking.and.returnValue(of({ ...appointment, slotId: 'other' }));
    component.submit();
    expect(component.state).toBe('mismatch');
  });

  it('returns to the same doctor after a conflict', () => {
    service.requestBooking.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.submit();
    component.chooseAnotherSlot();
    expect(router.navigate).toHaveBeenCalledWith(['/doctors', 'doctor']);
  });

  it('describes a not-covered result plainly and a 401 as not sent', () => {
    expect(component.coverage.chip).toBe('Non couverte');
    service.requestBooking.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.submit();
    expect(component.state).toBe('signed-out');
    expect(component.sessionExpired).toBeTrue();
  });

  it('reuses the same key and body after an uncertain failure', () => {
    service.requestBooking.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of(appointment));
    component.submit();
    expect(component.state).toBe('error');
    component.submit();
    expect(service.requestBooking.calls.argsFor(0)[1]).toBe(service.requestBooking.calls.argsFor(1)[1]);
    expect(service.requestBooking.calls.argsFor(0)[0]).toEqual({ doctorId: 'doctor', slotId: 'slot', eligibilityCheckId: 'check', proceedDespiteOutcome: true });
    expect(component.state).toBe('success');
  });

  it('prevents duplicate submissions while the request is in flight', () => {
    const response = new Subject<Appointment>();
    service.requestBooking.and.returnValue(response);
    component.submit();
    component.submit();
    expect(service.requestBooking).toHaveBeenCalledTimes(1);
    response.next(appointment);
    expect(component.state).toBe('success');
  });

  it('does not proceed without explicit consent for a non-covered result', () => {
    booking.proceedDespiteOutcome = undefined;
    component.ngOnInit();
    expect(component.state).toBe('missing');
    component.submit();
    expect(service.requestBooking).not.toHaveBeenCalled();
  });

  it('shows a conflict rather than a confirmation', () => {
    service.requestBooking.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.submit();
    expect(component.state).toBe('conflict');
    expect(booking.appointment).toBeUndefined();
  });

  it('sends an explicit uninsured request and keeps its key on retry', () => {
    booking.result = undefined; booking.withoutInsurance = true; component.ngOnInit();
    service.requestBooking.and.returnValues(throwError(() => new HttpErrorResponse({ status: 503 })), of(appointment));
    component.submit(); component.submit();
    expect(service.requestBooking.calls.argsFor(0)[0]).toEqual({ doctorId: 'doctor', slotId: 'slot', withoutInsurance: true, slotStartAt: booking.slot!.startAt });
    expect(service.requestBooking.calls.argsFor(0)[1]).toBe(service.requestBooking.calls.argsFor(1)[1]);
    expect(component.state).toBe('success');
  });
});
