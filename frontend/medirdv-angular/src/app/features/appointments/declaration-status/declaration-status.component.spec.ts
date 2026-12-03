import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { DeclarationService, DeclarationStatusResult } from '../../../core/appointments/declaration.service';
import { SessionService } from '../../../core/auth/session.service';
import { DeclarationStatusComponent } from './declaration-status.component';

describe('DeclarationStatusComponent', () => {
  let component: DeclarationStatusComponent;
  let service: jasmine.SpyObj<DeclarationService>;
  let session: SessionService;

  beforeEach(() => {
    service = jasmine.createSpyObj('DeclarationService', ['getStatus']);
    session = new SessionService();
    component = new DeclarationStatusComponent(service, session);
    component.appointmentId = 'a';
  });
  const signIn = (role: 'PATIENT' | 'DOCTOR') => session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'u', roles: [role] });

  it('allows both participant roles to request a status', () => {
    service.getStatus.and.returnValue(of({ appointmentId: 'a', status: 'ACCEPTED' }));
    signIn('PATIENT'); component.load(); expect(component.result).toBe('ACCEPTED');
    signIn('DOCTOR'); component.load(); expect(component.state).toBe('ready');
    expect(service.getStatus).toHaveBeenCalledWith('a', 't');
  });

  it('distinguishes missing and unavailable declarations', () => {
    signIn('PATIENT');
    service.getStatus.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.load(); expect(component.state).toBe('not-found');
    service.getStatus.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.load(); expect(component.state).toBe('error');
    expect(component.result).toBeUndefined();
  });

  it('rejects an unexpected status or appointment reference', () => {
    signIn('DOCTOR');
    service.getStatus.and.returnValue(of({ appointmentId: 'other', status: 'ACCEPTED' }));
    component.load(); expect(component.state).toBe('error');
    service.getStatus.and.returnValue(of({ appointmentId: 'a', status: 'UNKNOWN' } as unknown as DeclarationStatusResult));
    component.load(); expect(component.state).toBe('error');
  });

  it('handles forbidden access and clears an expired session', () => {
    signIn('PATIENT');
    service.getStatus.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    component.load(); expect(component.state).toBe('forbidden');
    service.getStatus.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load(); expect(component.state).toBe('signed-out'); expect(session.current).toBeUndefined();
  });
});
