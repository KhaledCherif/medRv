# Doctor profile editor: contract decision

Status: owner approved. The contract records this decision; the backend still needs to implement it.

UI-17 needs to load the signed-in doctor's existing profile before editing it. The current contract has `PUT /api/v1/doctors/me` and public `GET /api/v1/doctors/{doctorId}`, but no authenticated own-profile read. The authenticated user ID is not documented as the doctor profile ID, and a public profile may not be available to a newly registered doctor. The frontend must not infer that mapping or overwrite fields it cannot load.

Decision in `contracts/rest/profile.openapi.yaml`:

- Add bearer-protected `GET /api/v1/doctors/me`, deriving the doctor identity from the authenticated session. Return `200` with the existing `DoctorProfile` schema, `404` when no profile exists, and `401`/`403` for authentication or authorization failures.
- Keep `PUT /api/v1/doctors/me` for creation and updates. `displayName` stays required. On update, omitted optional fields are preserved; provided values replace the corresponding fields. An empty `bio` or `phone` clears that field, and an empty `specialtyIds` array clears specialties. Omission leaves a value unchanged. The server validates and authorizes the operation.
- `GET /api/v1/specialties` remains the catalog for specialty selection. Profile and catalog data continue to travel over REST through the Gateway.

An own-profile read must return all fields the editor may modify, including `displayName`, `bio`, `phone`, `specialties`, and `timezone` when present. If profile visibility or approval rules restrict public listings, they do not prevent the owner from reading their own profile. The backend implements these behaviors separately; synthetic frontend behavior does not prove backend integration.
