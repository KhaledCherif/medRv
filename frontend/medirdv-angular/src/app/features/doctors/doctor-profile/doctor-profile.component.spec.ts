import { ActivatedRoute, Router } from '@angular/router';
import { of, Subject } from 'rxjs';
import { AvailabilityService } from '../../../core/scheduling/availability.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { AvailableSlot } from '../../../core/scheduling/scheduling-api.models';
import { DoctorProfileComponent } from './doctor-profile.component';
import { BOOKING_STORAGE_KEY, BookingContextService } from '../../../core/appointments/booking-context.service';

describe('DoctorProfileComponent slot selection', () => {
  let component: DoctorProfileComponent;
  let availability: jasmine.SpyObj<AvailabilityService>;
  let slot: AvailableSlot;

  afterEach(() => sessionStorage.removeItem(BOOKING_STORAGE_KEY));

  beforeEach(() => {
    sessionStorage.removeItem(BOOKING_STORAGE_KEY);
    availability = jasmine.createSpyObj<AvailabilityService>('AvailabilityService', ['listAvailableSlots']);
    const route = { snapshot: { paramMap: { get: () => 'doctor' } } } as unknown as ActivatedRoute;
    const directory = jasmine.createSpyObj<DoctorDirectoryService>('DoctorDirectoryService', ['getDoctor']);
    directory.getDoctor.and.returnValue(of({ doctorId: 'doctor', displayName: 'Dr Exemple', specialties: [] }));
    slot = { slotId: 'slot', doctorId: 'doctor', startAt: new Date(Date.now() + 86400000).toISOString(), endAt: new Date(Date.now() + 88200000).toISOString(), status: 'FREE' };
    availability.listAvailableSlots.and.returnValue(of([slot]));
    component = new DoctorProfileComponent(route, directory, availability, new BookingContextService(), jasmine.createSpyObj<Router>('Router', ['navigate']));
    component.ngOnInit();
  });

  it('selects a future available slot and clears it when availability is refreshed', () => {
    component.selectSlot(slot);
    expect(component.selectedSlot).toEqual(slot);
    component.loadSlots();
    expect(component.selectedSlot).toBeUndefined();
  });

  it('does not load synthetic slots for a real doctor profile', () => {
    Object.defineProperty(component, 'schedulingUnavailable', { value: true });
    availability.listAvailableSlots.calls.reset();
    component.loadDoctor();
    expect(availability.listAvailableSlots).not.toHaveBeenCalled();
    expect(component.isLoading).toBeFalse();
  });

  it('does not start a simulated booking for real availability', () => {
    Object.defineProperty(component, 'bookingUnavailable', { value: true });
    component.selectSlot(slot);
    const router = (component as any).router as jasmine.SpyObj<Router>;
    component.continueToEligibility();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('does not offer or select past slots', () => {
    const past = { ...slot, startAt: new Date(Date.now() - 86400000).toISOString() };
    availability.listAvailableSlots.and.returnValue(of([past, slot]));
    component.loadSlots();
    component.selectSlot(past);
    expect(component.slots).toEqual([slot]);
    expect(component.selectedSlot).toBeUndefined();
  });

  it('ignores an older availability response after changing the date', () => {
    const oldRequest = new Subject<AvailableSlot[]>();
    const newRequest = new Subject<AvailableSlot[]>();
    availability.listAvailableSlots.and.returnValues(oldRequest, newRequest);
    component.loadSlots();
    component.changeWeek(1);
    newRequest.next([slot]);
    oldRequest.next([]);
    expect(component.slots).toEqual([slot]);
  });
});
