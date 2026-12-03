import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DoctorSearchComponent } from './features/doctors/doctor-search/doctor-search.component';
import { DoctorProfileComponent } from './features/doctors/doctor-profile/doctor-profile.component';
import { RegistrationComponent } from './features/auth/registration/registration.component';
import { MagicLinkLoginComponent } from './features/auth/magic-link-login/magic-link-login.component';
import { MagicLinkCallbackComponent } from './features/auth/magic-link-callback/magic-link-callback.component';
import { PatientDashboardComponent } from './features/patients/patient-dashboard/patient-dashboard.component';
import { EligibilityComponent } from './features/appointments/eligibility/eligibility.component';
import { BookingReviewComponent } from './features/appointments/booking-review/booking-review.component';
import { PatientAppointmentsComponent } from './features/appointments/patient-appointments/patient-appointments.component';
import { AppointmentDetailComponent } from './features/appointments/appointment-detail/appointment-detail.component';
import { EmailVerificationComponent } from './features/auth/email-verification/email-verification.component';
import { PatientProfileComponent } from './features/patients/patient-profile/patient-profile.component';
import { DoctorDashboardComponent } from './features/doctors/doctor-dashboard/doctor-dashboard.component';
import { DoctorEditorComponent } from './features/doctors/doctor-editor/doctor-editor.component';
import { DoctorScheduleComponent } from './features/doctors/doctor-schedule/doctor-schedule.component';
import { DoctorRequestsComponent } from './features/appointments/doctor-requests/doctor-requests.component';
import { DoctorAppointmentDetailComponent } from './features/appointments/doctor-appointment-detail/doctor-appointment-detail.component';
import { MfaSettingsComponent } from './features/auth/mfa-settings/mfa-settings.component';
import { NotificationsComponent } from './features/notifications/notifications/notifications.component';
import { DoctorAppointmentsComponent } from './features/appointments/doctor-appointments/doctor-appointments.component';

const routes: Routes = [{ path: 'doctors', component: DoctorSearchComponent }, { path: 'doctors/:doctorId', component: DoctorProfileComponent }, { path: 'register', component: RegistrationComponent }, { path: 'login', component: MagicLinkLoginComponent }, { path: 'auth/verify-email', component: EmailVerificationComponent }, { path: 'auth/magic-link', component: MagicLinkCallbackComponent }, { path: 'patient', component: PatientDashboardComponent }, { path: 'patient/profile', component: PatientProfileComponent }, { path: 'patient/appointments', component: PatientAppointmentsComponent }, { path: 'patient/appointments/:appointmentId', component: AppointmentDetailComponent }, { path: 'account/security', component: MfaSettingsComponent }, { path: 'notifications', component: NotificationsComponent }, { path: 'doctor/appointments', component: DoctorAppointmentsComponent }, { path: 'doctor', component: DoctorDashboardComponent }, { path: 'doctor/profile', component: DoctorEditorComponent }, { path: 'doctor/schedule', component: DoctorScheduleComponent }, { path: 'doctor/requests', component: DoctorRequestsComponent }, { path: 'doctor/appointments/:appointmentId', component: DoctorAppointmentDetailComponent }, { path: 'booking/eligibility', component: EligibilityComponent }, { path: 'booking/review', component: BookingReviewComponent }];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule { }
