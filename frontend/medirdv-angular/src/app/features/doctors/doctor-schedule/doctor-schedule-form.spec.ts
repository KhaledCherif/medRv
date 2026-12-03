import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';
import { DoctorScheduleService } from '../../../core/scheduling/doctor-schedule.service';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorScheduleComponent } from './doctor-schedule.component';

describe('Doctor schedule work-period form', () => {
  let fixture: ComponentFixture<DoctorScheduleComponent>;
  let api: jasmine.SpyObj<DoctorScheduleService>;

  beforeEach(async () => {
    api = jasmine.createSpyObj('DoctorScheduleService', ['list', 'create', 'isUncertain']);
    api.list.and.returnValue(of([]));
    api.isUncertain.and.returnValue(false);
    const session = new SessionService();
    session.start({ userId: 'doctor', accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, roles: ['DOCTOR'] });
    await TestBed.configureTestingModule({ declarations: [DoctorScheduleComponent], imports: [ReactiveFormsModule, RouterTestingModule], providers: [{ provide: DoctorScheduleService, useValue: api }, { provide: SessionService, useValue: session }] }).compileComponents();
    fixture = TestBed.createComponent(DoctorScheduleComponent);
    fixture.detectChanges();
  });

  it('renders date and typed hour fields and previews generated slots', () => {
    fixture.componentInstance.newSchedule();
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector<HTMLInputElement>('#work-date')?.type).toBe('date');
    expect(root.querySelector<HTMLInputElement>('#period-start-0')?.placeholder).toBe('HH:mm');
    fixture.componentInstance.periodForm.patchValue({ date: '2030-01-02', duration: 30 });
    fixture.componentInstance.periods.at(0).setValue({ start: '09:00', end: '10:00' });
    fixture.componentInstance.generatePreview();
    fixture.detectChanges();
    expect(root.textContent).toContain('2 créneau(x) à enregistrer');
    expect(root.textContent).toContain('09:00 – 09:30');
  });
});
