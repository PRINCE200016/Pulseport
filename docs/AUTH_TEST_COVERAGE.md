# Auth Test Coverage (M1.2-FIX)

Maps each required authentication scenario to the test that covers it. Integration tests run against
PostgreSQL via Testcontainers with the real security filter chain.

Abbreviations: `AF` = `auth/AuthFlowIntegrationTest`, `SF` = `security/SecurityFilterChainIntegrationTest`,
`TI` = `security/TenantIsolationIntegrationTest`, `AS` = `auth/AuthServiceTest` (unit),
`RT` = `security/RefreshTokenServiceIntegrationTest`, `JW` = `security/JwtServiceTest` (unit).

| Scenario | Expected result | Covered by |
|----------|-----------------|------------|
| Login success (email) | 200, access token, user summary, HttpOnly Secure SameSite=Lax refresh cookie | AF `loginSuccess`; AS `loginSuccess` |
| Login success (phone, single account) | 200 | AF `phoneLogin`; AS `loginSuccessSinglePhone` |
| Phone shared by several accounts | 400 `PHONE_LOGIN_AMBIGUOUS` | AF `phoneLogin`; AS `loginAmbiguousPhone` |
| Unknown account | 401 `INVALID_CREDENTIALS`, dummy BCrypt check runs | AF `unknownAndWrongPasswordAreIndistinguishable`; AS `loginUnknownUserRunsDummyBCrypt` |
| Wrong password | 401 `INVALID_CREDENTIALS` | AF `unknownAndWrongPasswordAreIndistinguishable`; AS `loginWrongPasswordThrowsInvalidCredentials` |
| Status PENDING / REJECTED / INACTIVE | Wrong password: 401 `INVALID_CREDENTIALS`; correct password: 403 `ACCOUNT_PENDING` / `ACCOUNT_REJECTED` (with reason) / `ACCOUNT_INACTIVE` | AF `accountStatusOnlyAfterCorrectPassword`; AS `loginPendingStatusAfterCorrectPassword`, `loginRejectedStatusAfterCorrectPassword`, `loginInactiveStatusAfterCorrectPassword` |
| Login rate limit per account | 6th attempt in 15 min: 429 `RATE_LIMITED` + `Retry-After`; rotating X-Forwarded-For does not reset it | SF `loginRateLimitPerAccount` |
| Login rate limit per IP | 31st attempt from one IP in 15 min: 429 `RATE_LIMITED` | SF `loginRateLimitPerIp` |
| Forgot-password rate limit | 4th request per email per hour: 429 `RATE_LIMITED` | SF `otpRateLimit` |
| Refresh rotation | New cookie differs from the old one | AF `refreshRotationAndTheftDetection`; RT `rotateRefreshToken` |
| Refresh token reuse (theft detection, D9) | Old cookie and current cookie both rejected with 401 `TOKEN_INVALID`; tokens revoked, not deleted | AF `refreshRotationAndTheftDetection`; RT `revokedReuseRevokesAllUserTokens` |
| Refresh with stale bearer header | Header ignored, refresh succeeds | AF `refreshIgnoresStaleBearer` |
| Logout | Cookie cleared; refresh afterwards: 401 `TOKEN_INVALID` | AF `logoutRevokesRefreshToken`, `refreshIgnoresStaleBearer` |
| OTP stored hashed | HMAC-SHA256, never plain text | AF `otpStoredAsHmac` |
| OTP wrong code | 401, attempt counter persisted | AF `failedAttemptsArePersisted`; AS `resetPasswordWrongCodeIncrementsAttempts` |
| OTP expired | 401 "Reset code has expired" | AF `expiredOtpRefused`; AS `resetPasswordExpiredCodeFails` |
| OTP 6th attempt | Refused even with the correct code | AF `failedAttemptsArePersisted`; AS `resetPasswordMaxAttemptsBlocked` |
| New OTP invalidates earlier ones | Earlier code refused | AF `newRequestInvalidatesPreviousOtps` |
| Used OTP cannot be reused | Second use refused | AF `usedOtpCannotBeReused`; AS `resetPasswordUsedOtpCannotBeReused` |
| Forgot-password for unknown email | Same 200 response, no email sent | AF `forgotPasswordUnknownEmail`; AS `forgotPasswordUserDoesNotExist` |
| Must change password | Other endpoints 403 `PASSWORD_CHANGE_REQUIRED`; `/auth/me` allowed; change-password returns new token and refresh cookie | AF `mustChangePasswordFlow`; AS `changePasswordSuccess` |
| Cross-gym access by id | 404 `NOT_FOUND` (never 403); same for other branch and non-existent id | TI `findByIdOutOfScopeIs404` |
| Tenant-filtered lists (request, REQUIRES_NEW, async) | Owner: own gym; branch admin: own branch; member: own gym; platform admin: all | TI `ownerScopedToGym`, `branchAdminScopedToBranch`, `memberScopedToGym`, `platformAdminSeesAll` |
| Gym BLOCKED | Login 403 `GYM_BLOCKED`; existing token 403 `GYM_BLOCKED` | AF `blockedGymCannotLogIn`; SF `subscriptionGuard`; AS `loginBlockedGymRejected` |
| Gym ON_HOLD / DELETION_SCHEDULED | ON_HOLD can log in, requests 403 `GYM_ON_HOLD`; pending deletion 403 `GYM_PENDING_DELETION` | AF `blockedGymCannotLogIn`; SF `subscriptionGuard`; AS `loginOnHoldGymAllowed` |
| Gym GRACE | 200 with `X-Gym-Status: GRACE` | SF `subscriptionGuard` |
| Missing token (D8) | 401 `TOKEN_INVALID` on URL-secured and method-secured endpoints | SF `missingToken`, `methodSecuredEndpointWithoutToken` |
| Invalid token | 401 `TOKEN_INVALID` | SF `badTokens`; JW access token tests |
| Expired token | 401 `TOKEN_EXPIRED` | SF `badTokens`; JW access token tests |
| Errors are JSON envelopes | Every filter rejection and unhandled filter exception returns the envelope | SF (all rejection tests assert JSON); `common/RequestIdFilterTest` |
