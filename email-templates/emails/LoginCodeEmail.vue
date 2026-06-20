<script setup lang="ts">
// Login verification code email. Rendered to a static MessageFormat HTML template at build time by
// scripts/build-emails.ts, once per locale. All human-readable copy comes from the `c` prop so the
// same layout renders in every language; dynamic runtime values use brace-free sentinels
// (__SITE_NAME__ etc.) that the build script rewrites to {0}..{3}. The @font-face web fonts
// (DM Sans / JetBrains Mono, matching the app) are injected into <head> by the build script.
import {Body, Column, Container, Head, Heading, Hr, Html, Row, Section, Text,} from '@vue-email/components'

interface Copy {
  heading: string
  greeting: string
  intro: string
  expire: string
  help: string
  reason: string
}

withDefaults(defineProps<{ c?: Copy }>(), {
  c: () => ({
    heading: 'Your verification code',
    greeting: 'Hi __USERNAME__,',
    intro: 'Use this code to sign in to __SITE_NAME__:',
    expire:
      'This code expires shortly. Do not share it with anyone. If you did not request it, you can safely ignore this email.',
    help: 'Need help? Contact us at __CONTACT__.',
    reason: 'You received this email because a sign-in was requested for this address on __SITE_NAME__.',
  }),
})

// shadcn design tokens mapped to hex literals (email clients do not support CSS variables/oklch).
const colors = {
  background: '#FFFFFF',
  foreground: '#1A1D21',
  muted: '#F5F5F5',
  mutedForeground: '#8A8F98',
  border: '#EBECF0',
  primary: '#E8453C',
  primaryForeground: '#FFFFFF',
}

// Matches the app's display font; the code uses the app's mono face. Clients without web-font
// support fall back to the respective system stacks.
const fontStack =
  "'DM Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif"
const monoStack = "'JetBrains Mono', ui-monospace, 'SF Mono', Menlo, Consolas, monospace"

const main = {
  backgroundColor: colors.muted,
  fontFamily: fontStack,
  margin: '0',
  padding: '32px 0',
}

const container = {
  backgroundColor: colors.background,
  border: `1px solid ${colors.border}`,
  borderRadius: '12px',
  margin: '0 auto',
  maxWidth: '480px',
  overflow: 'hidden',
}

const header = {
  borderBottom: `1px solid ${colors.border}`,
  padding: '24px 40px',
}

const brandMark = {
  backgroundColor: colors.primary,
  borderRadius: '8px',
  color: colors.primaryForeground,
  display: 'inline-block',
  fontSize: '15px',
  fontWeight: '700',
  height: '28px',
  lineHeight: '28px',
  textAlign: 'center' as const,
  width: '28px',
}

const brandName = {
  color: colors.foreground,
  fontSize: '17px',
  fontWeight: '700',
  margin: '0',
}

const content = {
  padding: '32px 40px',
}

const heading = {
  color: colors.foreground,
  fontSize: '22px',
  fontWeight: '600',
  lineHeight: '30px',
  margin: '0 0 16px',
}

const paragraph = {
  color: colors.foreground,
  fontSize: '15px',
  lineHeight: '24px',
  margin: '0 0 16px',
}

const codeBox = {
  backgroundColor: colors.muted,
  borderRadius: '10px',
  color: colors.primary,
  fontFamily: monoStack,
  fontSize: '32px',
  fontWeight: '700',
  letterSpacing: '8px',
  padding: '18px 0',
  textAlign: 'center' as const,
}

const helpText = {
  color: colors.mutedForeground,
  fontSize: '13px',
  lineHeight: '20px',
  margin: '20px 0 0',
}

const hr = {
  borderColor: colors.border,
  margin: '0',
}

const footer = {
  padding: '24px 40px',
}

const footerText = {
  color: colors.mutedForeground,
  fontSize: '12px',
  lineHeight: '18px',
  margin: '0 0 6px',
}
</script>

<template>
  <Html>
    <Head />
    <Body :style="main">
      <Container :style="container">
        <!-- Brand header -->
        <Section :style="header">
          <Row>
            <Column style="width: 36px;">
              <span :style="brandMark">S</span>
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
          <Section style="margin: 24px 0;">
            <Text :style="codeBox">__CODE__</Text>
          </Section>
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
