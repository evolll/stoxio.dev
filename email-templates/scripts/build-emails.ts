// Renders the vue-email templates to static HTML templates consumed by the backend at send time,
// once per locale. For each (template, locale):
//   1. render the .vue with that locale's copy to HTML;
//   2. inject the @font-face web fonts (DM Sans / JetBrains Mono) into <head> so the app's fonts are
//      used where the client supports web fonts.
// Runtime values stay as readable named tokens (__SITE_NAME__, __USERNAME__, __ACTIVATION_URL__,
// __CODE__, __CONTACT__, __LOGO_URL__) that the backend fills in with a plain string replace.
// No MessageFormat and no brace escaping, so the CSS braces in the output stay intact and valid.
// Body output: email-<name>_<tag>.html_template, plus email-<name>.html_template (English default).
// Subject output: email-<name>.subject_<tag>, plus email-<name>.subject (English default).
// Output dir: server/src/main/resources/email_templates.
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";
import { mkdir, writeFile } from "node:fs/promises";
import { render } from "@vue-email/render";
import ActivationEmail from "../emails/ActivationEmail.vue";
import LoginCodeEmail from "../emails/LoginCodeEmail.vue";
import { LOCALES } from "../emails/copy";

const here = dirname(fileURLToPath(import.meta.url));
const outDir = resolve(here, "../../server/src/main/resources/email_templates");

// @font-face rules mapping the app's fonts to Google Fonts woff2 files. Clients without web-font
// support fall back to the system stacks declared inline on each element.
const FONT_FACE = `<style>
@font-face {
  font-family: 'DM Sans';
  font-style: normal;
  font-weight: 400;
  src: url('https://fonts.gstatic.com/s/dmsans/v15/rP2tp2ywxg089UriI5-g4vlH9VoD8CmcqZG40F9JadbnoEwAopxRRA.woff2') format('woff2');
}
@font-face {
  font-family: 'DM Sans';
  font-style: normal;
  font-weight: 600;
  src: url('https://fonts.gstatic.com/s/dmsans/v15/rP2tp2ywxg089UriI5-g4vlH9VoD8CmcqZG40F9JadbnoEwAopxRRA.woff2') format('woff2');
}
@font-face {
  font-family: 'JetBrains Mono';
  font-style: normal;
  font-weight: 700;
  src: url('https://fonts.gstatic.com/s/jetbrainsmono/v23/tDba2o-flEEny0FZhsfKu5WU4zr3E_BX0PnT8RD8yKxjPVmUsaaDhw.woff2') format('woff2');
}
</style>`;

function injectFonts(html: string): string {
    // Place the web-font declarations just before </head> so they apply before the body renders.
    return html.replace("</head>", `${FONT_FACE}\n  </head>`);
}

async function writeBoth(fileName: string, tag: string, isDefault: boolean, content: string) {
    await writeFile(resolve(outDir, `${fileName}_${tag}`), content, "utf-8");
    if (isDefault) {
        await writeFile(resolve(outDir, fileName), content, "utf-8");
    }
}

async function build() {
    await mkdir(outDir, { recursive: true });

    for (const locale of LOCALES) {
        const isDefault = locale.tag === "en";

        const activationHtml = await render(ActivationEmail as never, { c: locale.activation }, { pretty: true });
        await writeBoth("email-activation.html_template", locale.tag, isDefault, injectFonts(activationHtml));
        await writeBoth("email-activation.subject", locale.tag, isDefault, locale.activationSubject);

        const loginHtml = await render(LoginCodeEmail as never, { c: locale.loginCode }, { pretty: true });
        await writeBoth("email-login-code.html_template", locale.tag, isDefault, injectFonts(loginHtml));
        await writeBoth("email-login-code.subject", locale.tag, isDefault, locale.loginCodeSubject);

        console.log(`Rendered templates for locale '${locale.tag}'`);
    }

    console.log(`Output: ${outDir}`);
}

build().catch((e) => {
    console.error(e);
    process.exit(1);
});
