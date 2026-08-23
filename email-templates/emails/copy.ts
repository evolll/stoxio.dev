// Per-locale email copy. Each entry is rendered into its own static HTML template
// (email-<name>_<tag>.html_template). The 'en' copy is also written as the default (no suffix) file
// the backend falls back to. Runtime values stay as named sentinels such as __SITE_NAME__,
// __USERNAME__, __ACTIVATION_URL__, __CODE__, __CONTACT__, and __LOGO_URL__.

export interface ActivationCopy {
    heading: string;
    greeting: string;
    intro: string;
    button: string;
    linkHint: string;
    expire: string;
    help: string;
    reason: string;
}

export interface LoginCodeCopy {
    heading: string;
    greeting: string;
    intro: string;
    expire: string;
    help: string;
    reason: string;
}

export interface LocaleEmails {
    // Maps to Locale.toLanguageTag() on the backend, which equals the frontend i18n locale key.
    tag: string;
    activationSubject: string;
    loginCodeSubject: string;
    activation: ActivationCopy;
    loginCode: LoginCodeCopy;
}

export const LOCALES: LocaleEmails[] = [
    {
        tag: "en",
        activationSubject: "[__SITE_NAME__] Confirm your email",
        loginCodeSubject: "[__SITE_NAME__] Your verification code",
        activation: {
            heading: "Confirm your email",
            greeting: "Hi __USERNAME__,",
            intro: "Welcome to __SITE_NAME__. Confirm this address to activate your account and start using it.",
            button: "Activate account",
            linkHint: "Or paste this link into your browser:",
            expire: "This link will expire soon. If you did not create an account, you can safely ignore this email.",
            help: "Need help? Contact us at __CONTACT__.",
            reason: "You received this email because an account was created with this address on __SITE_NAME__.",
        },
        loginCode: {
            heading: "Your verification code",
            greeting: "Hi __USERNAME__,",
            intro: "Use this code to sign in to __SITE_NAME__:",
            expire: "This code expires shortly. Do not share it with anyone. If you did not request it, you can safely ignore this email.",
            help: "Need help? Contact us at __CONTACT__.",
            reason: "You received this email because a sign-in was requested for this address on __SITE_NAME__.",
        },
    },
    {
        tag: "zh-Hans",
        activationSubject: "[__SITE_NAME__] 确认你的邮箱",
        loginCodeSubject: "[__SITE_NAME__] 你的验证码",
        activation: {
            heading: "确认你的邮箱",
            greeting: "__USERNAME__，你好：",
            intro: "欢迎使用 __SITE_NAME__。确认此邮箱即可激活账号并开始使用。",
            button: "激活账号",
            linkHint: "或将以下链接粘贴到浏览器打开：",
            expire: "该链接即将过期。如果不是你本人注册，请忽略此邮件。",
            help: "需要帮助？请联系 __CONTACT__。",
            reason: "你收到此邮件，是因为有人使用此邮箱在 __SITE_NAME__ 注册了账号。",
        },
        loginCode: {
            heading: "你的验证码",
            greeting: "__USERNAME__，你好：",
            intro: "使用以下验证码登录 __SITE_NAME__：",
            expire: "验证码很快过期，请勿向任何人泄露。如果不是你本人操作，请忽略此邮件。",
            help: "需要帮助？请联系 __CONTACT__。",
            reason: "你收到此邮件，是因为有人请求使用此邮箱登录 __SITE_NAME__。",
        },
    },
];
