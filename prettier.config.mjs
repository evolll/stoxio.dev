/** @type {import("prettier").Config} */
const config = {
    printWidth: 120,
    tabWidth: 4,
    useTabs: false,
    semi: true,
    singleQuote: false,
    trailingComma: "all",
    bracketSpacing: true,
    bracketSameLine: false,
    arrowParens: "always",
    endOfLine: "lf",
    htmlWhitespaceSensitivity: "css",
    vueIndentScriptAndStyle: false,
    overrides: [
        {
            files: [
                "*.css",
                "*.scss",
                "*.less",
                "*.html",
                "*.htm",
                "*.vue",
                "*.json",
                "*.json5",
                "*.jsonc",
                "*.yaml",
                "*.yml",
            ],
            options: {
                tabWidth: 2,
            },
        },
    ],
};

export default config;
