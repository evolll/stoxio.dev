import { apiGet, apiPost } from "../api";
import type {
    ActivationRequest,
    AuthResult,
    LoginRequest,
    RegisterPolicy,
    RegisterRequest,
    UserVo,
    VerificationRequest,
} from "../types";

export const authApi = {
    login: (body: LoginRequest) => apiPost<AuthResult>("/auth/login", body),
    register: (body: RegisterRequest) => apiPost<UserVo>("/auth/register", body),
    activate: (body: ActivationRequest) => apiPost<void>("/auth/register/activation", body),
    resendVerification: (body: VerificationRequest) => apiPost<void>("/auth/register/verification", body),
    getRegisterPolicy: () => apiGet<RegisterPolicy>("/auth/register/policy"),
};
