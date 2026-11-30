# MedirdvAngular

This project was generated with [Angular CLI](https://github.com/angular/angular-cli) version 16.1.0.

## Development server

Run `ng serve` for a dev server. Navigate to `http://localhost:4200/`. The application will automatically reload if you change any of the source files.

## Code scaffolding

Run `ng generate component component-name` to generate a new component. You can also use `ng generate directive|pipe|service|class|guard|interface|enum|module`.

## Build

Run `ng build` to build the project. The build artifacts will be stored in the `dist/` directory.

## Running unit tests

Run `ng test` to execute the unit tests via [Karma](https://karma-runner.github.io).

## Authentication demo

Auth uses synthetic responses by default (`AuthService.useMockData`). Login accepts a synthetic email except `unknown@example.test`, which demonstrates the account-not-found state. Open `/auth/verify-email?token=demo-verification` to demonstrate successful email verification; other nonempty tokens demonstrate the invalid-link state. These fixtures do not send email, create accounts, enforce token expiry or single use, or verify an actual account. The real verification flow posts the token to `/api/v1/auth/verify-email` through the Gateway. The verification email must link to this frontend route with the token query parameter.

There is no reviewed resend-verification endpoint yet, so the screen does not offer a resend action. After a temporary failure, a user can open the original email link again; actual token validity is determined by Auth Service. Patient profile setup after sign-in remains UI-15 work.

## Running end-to-end tests

Run `ng e2e` to execute the end-to-end tests via a platform of your choice. To use this command, you need to first add a package that implements end-to-end testing capabilities.

## Further help

To get more help on the Angular CLI use `ng help` or go check out the [Angular CLI Overview and Command Reference](https://angular.io/cli) page.
