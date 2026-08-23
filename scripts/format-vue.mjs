import {createRequire} from "node:module";
import {readdir, readFile, writeFile} from "node:fs/promises";
import {extname, join, relative} from "node:path";
import {pathToFileURL} from "node:url";

const ignoredDirectoryNames = new Set([".git", ".gradle", ".tmp", "build", "coverage", "dist", "node_modules"]);

const scriptParsers = new Map([
    ["js", "babel"],
    ["javascript", "babel"],
    ["jsx", "babel"],
    ["ts", "typescript"],
    ["tsx", "babel-ts"],
    ["typescript", "typescript"],
]);

async function main() {
    const {mode} = parseArguments(process.argv.slice(2));
    const rootDirectory = process.cwd();
    const prettier = await loadPrettier(rootDirectory);
    const vueFiles = await findVueFiles(rootDirectory);
    let changedFileCount = 0;

    for (const filePath of vueFiles) {
        const source = await readFile(filePath, "utf8");
        const formattedSource = await formatVueFile(filePath, source, prettier);

        if (source === formattedSource) {
            continue;
        }

        changedFileCount += 1;
        const displayPath = relative(rootDirectory, filePath);

        if (mode === "write") {
            await writeFile(filePath, formattedSource, "utf8");
            console.log(`Formatted ${displayPath}`);
        } else {
            console.log(`Needs formatting: ${displayPath}`);
        }
    }

    if (mode === "check" && changedFileCount > 0) {
        process.exitCode = 1;
    }

    const action = mode === "write" ? "Formatted" : "Checked";
    console.log(`${action} ${vueFiles.length} Vue files.`);
}

function parseArguments(args) {
    const writeRequested = args.includes("--write");
    const checkRequested = args.includes("--check");
    const hasUnknownArgument = args.some((argument) => argument !== "--write" && argument !== "--check");

    if (writeRequested === checkRequested || hasUnknownArgument) {
        throw new Error("Usage: node scripts/format-vue.mjs --write|--check");
    }

    return {mode: writeRequested ? "write" : "check"};
}

async function loadPrettier(rootDirectory) {
    const require = createRequire(import.meta.url);
    const prettierPath = require.resolve("prettier", {paths: [rootDirectory]});
    const prettierModule = await import(pathToFileURL(prettierPath).href);

    return prettierModule.default ?? prettierModule;
}

async function findVueFiles(directory) {
    const entries = await readdir(directory, {withFileTypes: true});
    const vueFiles = [];

    for (const entry of entries) {
        if (entry.isDirectory()) {
            if (ignoredDirectoryNames.has(entry.name)) {
                continue;
            }

            vueFiles.push(...(await findVueFiles(join(directory, entry.name))));
            continue;
        }

        if (entry.isFile() && extname(entry.name) === ".vue") {
            vueFiles.push(join(directory, entry.name));
        }
    }

    return vueFiles.sort();
}

async function formatVueFile(filePath, source, prettier) {
    const resolvedConfig = (await prettier.resolveConfig(filePath, {editorconfig: true})) ?? {};
    const baseOptions = {
        ...resolvedConfig,
        filepath: filePath,
        parser: "vue",
        tabWidth: 2,
    };
    let formattedSource = await prettier.format(source, baseOptions);
    const scriptBlocks = findScriptBlocks(formattedSource);

    for (let index = scriptBlocks.length - 1; index >= 0; index -= 1) {
        const scriptBlock = scriptBlocks[index];

        if (getAttributeValue(scriptBlock.openingTag, "src") !== undefined) {
            continue;
        }

        const scriptContent = await prettier.format(scriptBlock.content, {
            ...baseOptions,
            parser: getScriptParser(scriptBlock.openingTag),
            tabWidth: 4,
        });
        const normalizedContent = normalizeBlockContent(scriptContent);

        formattedSource =
            formattedSource.slice(0, scriptBlock.contentStart) +
            normalizedContent +
            formattedSource.slice(scriptBlock.contentEnd);
    }

    return formattedSource;
}

function findScriptBlocks(source) {
    const scriptBlocks = [];
    let searchIndex = 0;

    while (searchIndex < source.length) {
        const openingStart = findTag(source, "script", searchIndex, false);

        if (openingStart < 0) {
            break;
        }

        const openingEnd = findTagEnd(source, openingStart);

        if (openingEnd < 0) {
            throw new Error("Unable to parse a Vue script opening tag.");
        }

        const closingStart = findTag(source, "script", openingEnd, true);

        if (closingStart < 0) {
            throw new Error("Unable to parse a Vue script block.");
        }

        const closingEnd = findTagEnd(source, closingStart);

        if (closingEnd < 0) {
            throw new Error("Unable to parse a Vue script closing tag.");
        }

        scriptBlocks.push({
            openingTag: source.slice(openingStart, openingEnd),
            content: source.slice(openingEnd, closingStart),
            contentStart: openingEnd,
            contentEnd: closingStart,
        });
        searchIndex = closingEnd;
    }

    return scriptBlocks;
}

function findTag(source, tagName, startIndex, closingTag) {
    const marker = closingTag ? `</${tagName}` : `<${tagName}`;
    let searchIndex = startIndex;

    while (searchIndex < source.length) {
        const commentStart = source.indexOf("<!--", searchIndex);
        const tagStart = source.indexOf(marker, searchIndex);

        if (tagStart < 0) {
            return -1;
        }

        if (commentStart >= 0 && commentStart < tagStart) {
            const commentEnd = source.indexOf("-->", commentStart + 4);

            if (commentEnd < 0) {
                return -1;
            }

            searchIndex = commentEnd + 3;
            continue;
        }

        const nextCharacter = source[tagStart + marker.length];

        if (nextCharacter === ">" || isWhitespace(nextCharacter)) {
            return tagStart;
        }

        searchIndex = tagStart + marker.length;
    }

    return -1;
}

function findTagEnd(source, tagStart) {
    if (tagStart < 0) {
        return -1;
    }

    let quoteCharacter = null;

    for (let index = tagStart; index < source.length; index += 1) {
        const character = source[index];

        if (quoteCharacter !== null) {
            if (character === quoteCharacter) {
                quoteCharacter = null;
            }
            continue;
        }

        if (character === '"' || character === "'") {
            quoteCharacter = character;
        } else if (character === ">") {
            return index + 1;
        }
    }

    return -1;
}

function getAttributeValue(tag, targetName) {
    let index = 1;

    while (index < tag.length && !isWhitespace(tag[index]) && tag[index] !== ">") {
        index += 1;
    }

    while (index < tag.length) {
        while (index < tag.length && (isWhitespace(tag[index]) || tag[index] === "/")) {
            index += 1;
        }

        if (index >= tag.length || tag[index] === ">") {
            return undefined;
        }

        const nameStart = index;

        while (
            index < tag.length &&
            !isWhitespace(tag[index]) &&
            tag[index] !== "=" &&
            tag[index] !== "/" &&
            tag[index] !== ">"
            ) {
            index += 1;
        }

        const attributeName = tag.slice(nameStart, index).toLowerCase();

        while (index < tag.length && isWhitespace(tag[index])) {
            index += 1;
        }

        let attributeValue = "";

        if (tag[index] === "=") {
            index += 1;

            while (index < tag.length && isWhitespace(tag[index])) {
                index += 1;
            }

            const quoteCharacter = tag[index];

            if (quoteCharacter === '"' || quoteCharacter === "'") {
                index += 1;
                const valueStart = index;

                while (index < tag.length && tag[index] !== quoteCharacter) {
                    index += 1;
                }

                attributeValue = tag.slice(valueStart, index);
                index += 1;
            } else {
                const valueStart = index;

                while (index < tag.length && !isWhitespace(tag[index]) && tag[index] !== ">") {
                    index += 1;
                }

                attributeValue = tag.slice(valueStart, index);
            }
        }

        if (attributeName === targetName.toLowerCase()) {
            return attributeValue;
        }
    }

    return undefined;
}

function getScriptParser(openingTag) {
    const language = getAttributeValue(openingTag, "lang")?.toLowerCase() ?? "";

    return scriptParsers.get(language) ?? "babel";
}

function normalizeBlockContent(content) {
    const trimmedContent = content.trim();

    return trimmedContent.length === 0 ? "\n" : `\n${trimmedContent}\n`;
}

function isWhitespace(character) {
    return character === " " || character === "\n" || character === "\r" || character === "\t" || character === "\f";
}

main().catch((error) => {
    console.error(error instanceof Error ? error.message : error);
    process.exitCode = 1;
});
