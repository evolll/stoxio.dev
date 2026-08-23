import { apiGet, apiPut } from "../api";
import type {
    ChangePasswordRequest,
    InvestmentPreference,
    UpdateEmailRequest,
    UserPreferences,
    UserVo,
} from "../types";

export const userApi = {
    me: () => apiGet<UserVo>("/user"),
    changePassword: (body: ChangePasswordRequest) => apiPut<void>("/user/password", body),
    updateEmail: (body: UpdateEmailRequest) => apiPut<UserVo>("/user/email", body),
    getPreferences: () => apiGet<UserPreferences>("/user/preferences"),
    updatePreferences: (prefs: UserPreferences) => apiPut<UserPreferences>("/user/preferences", prefs),
    getInvestmentPreference: () => apiGet<InvestmentPreference>("/user/investment-preference"),
    updateInvestmentPreference: (preference: InvestmentPreference) =>
        apiPut<InvestmentPreference>("/user/investment-preference", preference),
};
