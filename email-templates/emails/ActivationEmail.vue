<script setup lang="ts">
// Activation email. Rendered to a static MessageFormat HTML template at build time by
// scripts/build-emails.ts, once per locale. All human-readable copy comes from the `c` prop so the
// same layout renders in every language; dynamic runtime values use brace-free sentinels
// (__SITE_NAME__ etc.) that the backend replaces at send time. The @font-face web fonts
// (DM Sans / JetBrains Mono, matching the app) are injected into <head> by the build script.
import { Body, Button, Column, Container, Head, Heading, Hr, Html, Row, Section, Text } from "@vue-email/components";

interface Copy {
    heading: string;
    greeting: string;
    intro: string;
    button: string;
    linkHint: string;
    expire: string;
    help: string;
    reason: string;
}

withDefaults(defineProps<{ c?: Copy }>(), {
    c: () => ({
        heading: "Confirm your email",
        greeting: "Hi __USERNAME__,",
        intro: "Welcome to __SITE_NAME__. Confirm this address to activate your account and start using it.",
        button: "Activate account",
        linkHint: "Or paste this link into your browser:",
        expire: "This link will expire soon. If you did not create an account, you can safely ignore this email.",
        help: "Need help? Contact us at __CONTACT__.",
        reason: "You received this email because an account was created with this address on __SITE_NAME__.",
    }),
});

// shadcn design tokens mapped to hex literals (email clients do not support CSS variables/oklch).
const colors = {
    background: "#FFFFFF",
    foreground: "#1A1D21",
    muted: "#F5F5F5",
    mutedForeground: "#8A8F98",
    border: "#EBECF0",
    primary: "#E8453C",
    primaryForeground: "#FFFFFF",
};

// Matches the app's display font; clients without web-font support fall back to the system stack.
const fontStack = "'DM Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif";

const main = {
    backgroundColor: colors.muted,
    fontFamily: fontStack,
    margin: "0",
    padding: "32px 0",
};

const container = {
    backgroundColor: colors.background,
    border: `1px solid ${colors.border}`,
    borderRadius: "12px",
    margin: "0 auto",
    maxWidth: "480px",
    overflow: "hidden",
};

const header = {
    borderBottom: `1px solid ${colors.border}`,
    padding: "24px 40px",
};

const brandMark = {
    backgroundColor: colors.primary,
    borderRadius: "8px",
    color: colors.primaryForeground,
    display: "inline-block",
    fontSize: "15px",
    fontWeight: "700",
    height: "28px",
    lineHeight: "28px",
    textAlign: "center" as const,
    width: "28px",
};

const brandName = {
    color: colors.foreground,
    fontSize: "17px",
    fontWeight: "700",
    margin: "0",
};

const content = {
    padding: "32px 40px",
};

const heading = {
    color: colors.foreground,
    fontSize: "22px",
    fontWeight: "600",
    lineHeight: "30px",
    margin: "0 0 16px",
};

const paragraph = {
    color: colors.foreground,
    fontSize: "15px",
    lineHeight: "24px",
    margin: "0 0 16px",
};

const button = {
    backgroundColor: colors.primary,
    borderRadius: "8px",
    color: colors.primaryForeground,
    display: "inline-block",
    fontSize: "15px",
    fontWeight: "600",
    padding: "13px 32px",
    textDecoration: "none",
};

const linkBox = {
    backgroundColor: colors.muted,
    borderRadius: "8px",
    color: colors.primary,
    fontSize: "13px",
    lineHeight: "20px",
    margin: "0",
    padding: "12px 16px",
    wordBreak: "break-all" as const,
};

const helpText = {
    color: colors.mutedForeground,
    fontSize: "13px",
    lineHeight: "20px",
    margin: "20px 0 0",
};

const hr = {
    borderColor: colors.border,
    margin: "0",
};

const footer = {
    padding: "24px 40px",
};

const footerText = {
    color: colors.mutedForeground,
    fontSize: "12px",
    lineHeight: "18px",
    margin: "0 0 6px",
};
</script>

<template>
  <Html>
    <Head />
    <Body :style="main">
      <Container :style="container">
        <!-- Brand header -->
        <Section :style="header">
          <Row>
            <Column style="width: 36px">
              <img
                :src="'__LOGO_URL__'"
                width="28"
                height="28"
                alt="Stoxio"
                style="display: block; border: 0; outline: none; text-decoration: none"
              />
              <svg
                xmlns="http://www.w3.org/2000/svg"
                width="28"
                height="28"
                viewBox="0 0 28 28"
                style="display: none"
                aria-hidden="true"
              >
                <defs>
                  <linearGradient id="eb" x1="0" y1="0" x2="28" y2="21">
                    <stop offset="0%" stop-color="#E8453C" />
                    <stop offset="100%" stop-color="#FF6B5A" />
                  </linearGradient>
                </defs>
                <rect x="5" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="7" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="9" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="11" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="13" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="15" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="17" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="19" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="21" y="7" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="5" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="7" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="9" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="11" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="13" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="15" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="17" y="9" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="5" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="7" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="9" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="11" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="13" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="15" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="17" y="11" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="7" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="9" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="11" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="13" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="15" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="17" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="19" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="21" y="13" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="9" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="11" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="13" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="15" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="17" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="19" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="21" y="15" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="9" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="11" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="13" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="15" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="17" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="19" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="21" y="17" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="5" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
                <rect x="7" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="9" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="11" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="13" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="15" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" />
                <rect x="17" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".70" />
                <rect x="19" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".45" />
                <rect x="21" y="19" width="2" height="2" rx="0.3" fill="url(#eb)" opacity=".20" />
              </svg>
            </Column>
            <Column>
              <Text :style="brandName">__SITE_NAME__</Text>
            </Column>
          </Row>
        </Section>

        <!-- Body -->
        <Section :style="content">
          <Heading :style="heading">{{ c.heading }}</Heading>
          <Text :style="paragraph">{{ c.greeting }}</Text>
          <Text :style="paragraph">{{ c.intro }}</Text>
          <Section style="margin: 28px 0; text-align: center">
            <Button :href="'__ACTIVATION_URL__'" :style="button">{{ c.button }}</Button>
          </Section>
          <Text :style="paragraph">{{ c.linkHint }}</Text>
          <Text :style="linkBox">__ACTIVATION_URL__</Text>
          <Text :style="helpText">{{ c.expire }}</Text>
        </Section>

        <Hr :style="hr" />

        <!-- Footer -->
        <Section :style="footer">
          <Text :style="footerText">{{ c.help }}</Text>
          <Text :style="footerText">{{ c.reason }}</Text>
        </Section>
      </Container>
    </Body>
  </Html>
</template>
