import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { SessionService } from '../../../core/auth/session.service';
import { BookingReviewComponent } from './booking-review.component';

describe('BookingReviewComponent', () => {
  let component: BookingReviewComponent;
  let booking: BookingContextService;
  let service: jasmine.SpyObj<AppointmentService>;
  let appointment: Appointment;

  beforeEach(() => {
    booking = new BookingContextService();
    const startAt = new Date(Date.now() + 86400000).toISOString();
    booking.selectSlot({ slotId: 'slot', doctorId: 'doctor', startAt, endAt: startAt, status: 'FREE' });
    booking.result = { eligibilityCheckId: 'check', doctorId: 'doctor', slotId: 'slot', outcome: 'NOT_COVERED', checkedAt: new Date().toISOString(), decisionRequired: true };
    booking.proceedDespiteOutcome = true;
    const session = new SessionService();
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    service = jasmine.createSpyObj<AppointmentService>('AppointmentService', ['requestBooking']);
    appointment = { appointmentId: 'appointment', patientId: 'patient', doctorId: 'doctor', slotId: 'slot', startAt, requestedAt: new Date().toISOString(), status: 'PENDING_CONFIRMATION' };
    component = new BookingReviewComponent(booking, session, service, jasmine.createSpyObj<Router>('Router', ['navigate']));
    component.ngOnInit();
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
