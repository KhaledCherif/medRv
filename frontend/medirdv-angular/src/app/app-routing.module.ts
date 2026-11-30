import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DoctorSearchComponent } from './features/doctor-search/doctor-search.component';
import { DoctorProfileComponent } from './features/doctor-profile/doctor-profile.component';
import { RegistrationComponent } from './features/registration/registration.component';
import { MagicLinkLoginComponent } from './features/magic-link-login/magic-link-login.component';

const routes: Routes = [{ path: 'doctors', component: DoctorSearchComponent }, { path: 'doctors/:doctorId', component: DoctorProfileComponent }, { path: 'register', component: RegistrationComponent }, { path: 'login', component: MagicLinkLoginComponent }];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule { }
