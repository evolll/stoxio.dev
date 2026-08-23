import { readFile, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { Resvg } from "@resvg/resvg-js";

const here = dirname(fileURLToPath(import.meta.url));
const publicDir = resolve(here, "../public");
const input = resolve(publicDir, "logo-icon.svg");
const output = resolve(publicDir, "logo.png");

const svg = await readFile(input);
const resvg = new Resvg(svg, {
    fitTo: {
        mode: "width",
        value: 128,
    },
    shapeRendering: 2,
});

await writeFile(output, resvg.render().asPng());
