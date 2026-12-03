import { of, throwError } from 'rxjs';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';
import { PatientNameComponent } from './patient-name.component';

describe('PatientNameComponent', () => {
  it('displays only a matching authorized lookup and tolerates failures', () => {
    const service = jasmine.createSpyObj<DoctorDashboardService>('DoctorDashboardService', ['getPatientName']);
    const session = new SessionService(); session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: 'd', roles: ['DOCTOR'] });
    const component = new PatientNameComponent(service, session); component.appointmentId = 'a';
    service.getPatientName.and.returnValue(of({ appointmentId: 'other', displayName: 'Wrong' })); component.ngOnChanges(); expect(component.name).toBe('');
    service.getPatientName.and.returnValue(of({ appointmentId: 'a', displayName: 'Patient' })); component.ngOnChanges(); expect(component.name).toBe('Patient');
    service.getPatientName.and.returnValue(of({ appointmentId: 'a', displayName: 'Patient', phone: '0123456789' })); component.ngOnChanges(); expect(component.phone).toBe('0123456789');
    service.getPatientName.and.returnValue(throwError(() => new Error('unavailable'))); component.ngOnChanges(); expect(component.name).toBe('');
    expect(component.phone).toBe('');
  });
});
