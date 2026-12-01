import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { HttpClientModule } from '@angular/common/http';
import { ReactiveFormsModule } from '@angular/forms';

import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
import { DoctorSearchComponent } from './features/doctor-search/doctor-search.component';
import { DoctorProfileComponent } from './features/doctor-profile/doctor-profile.component';
import { RegistrationComponent } from './features/registration/registration.component';
import { MagicLinkLoginComponent } from './features/magic-link-login/magic-link-login.component';
import { MagicLinkCallbackComponent } from './features/magic-link-callback/magic-link-callback.component';
import { PatientDashboardComponent } from './features/patient-dashboard/patient-dashboard.component';
import { EligibilityComponent } from './features/eligibility/eligibility.component';
import { BookingReviewComponent } from './features/booking-review/booking-review.component';
import { PatientAppointmentsComponent } from './features/patient-appointments/patient-appointments.component';
import { AppointmentDetailComponent } from './features/appointment-detail/appointment-detail.component';
import { EmailVerificationComponent } from './features/email-verification/email-verification.component';
import { PatientProfileComponent } from './features/patient-profile/patient-profile.component';
import { DoctorDashboardComponent } from './features/doctor-dashboard/doctor-dashboard.component';
import { DoctorEditorComponent } from './features/doctor-editor/doctor-editor.component';
import { DoctorScheduleComponent } from './features/doctor-schedule/doctor-schedule.component';
import { DoctorRequestsComponent } from './features/doctor-requests/doctor-requests.component';
import { DoctorAppointmentDetailComponent } from './features/doctor-appointment-detail/doctor-appointment-detail.component';
import { DeclarationStatusComponent } from './features/declaration-status/declaration-status.component';
import { MfaSettingsComponent } from './features/mfa-settings/mfa-settings.component';
import { NotificationsComponent } from './features/notifications/notifications.component';
import { DoctorAppointmentsComponent } from './features/doctor-appointments/doctor-appointments.component';
import { PatientNameComponent } from './features/patient-name/patient-name.component';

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
