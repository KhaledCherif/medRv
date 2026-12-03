import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { HttpClientModule } from '@angular/common/http';
import { ReactiveFormsModule } from '@angular/forms';

import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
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
import { DeclarationStatusComponent } from './features/appointments/declaration-status/declaration-status.component';
import { MfaSettingsComponent } from './features/auth/mfa-settings/mfa-settings.component';
import { NotificationsComponent } from './features/notifications/notifications/notifications.component';
import { DoctorAppointmentsComponent } from './features/appointments/doctor-appointments/doctor-appointments.component';
import { PatientNameComponent } from './features/shared/patient-name/patient-name.component';

@NgModule({
  declarations: [
    AppComponent,
    DoctorSearchComponent,
    DoctorProfileComponent,
    RegistrationComponent,
    MagicLinkLoginComponent,
    MagicLinkCallbackComponent,
    PatientDashboardComponent,
    EligibilityComponent,
    BookingReviewComponent,
    PatientAppointmentsComponent,
    AppointmentDetailComponent,
    EmailVerificationComponent,
    PatientProfileComponent,
    DoctorDashboardComponent,
    DoctorEditorComponent,
    DoctorScheduleComponent,
    DoctorRequestsComponent,
    DoctorAppointmentDetailComponent,
    DeclarationStatusComponent,
    MfaSettingsComponent,
    NotificationsComponent,
    DoctorAppointmentsComponent,
    PatientNameComponent
  ],
  imports: [
    BrowserModule,
    AppRoutingModule,
    HttpClientModule,
    ReactiveFormsModule
  ],
  providers: [],
  bootstrap: [AppComponent]
})
export class AppModule { }
