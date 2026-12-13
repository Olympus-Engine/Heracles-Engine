import { lstat, readFile, readdir, unlink, writeFile } from "node:fs/promises";
import { join } from "node:path";

const manifest = ".heracles-wiki-pages.json";
const pageName = /^(?:[A-Za-z0-9][A-Za-z0-9-]*|_Sidebar|_Footer)\.md$/;

async function isFile(path) {
    try {
        if (!(await lstat(path)).isFile()) throw new Error("Expected a regular file: " + path);
        return true;
    } catch (error) {
        if (error.code === "ENOENT") return false;
        throw error;
    }
}

function wikiMarkdown(content, pages, repositoryFiles) {
    return content.replace(/\]\(([^\s()#]+)(#[^\s()]*)?\)/g, (original, target, fragment = "") => {
        if (pageName.test(target)) {
            if (!pages.has(target)) throw new Error("Unknown wiki page: " + target);
            return "](" + target.slice(0, -3) + fragment + ")";
        }
        if (target.startsWith("../")) {
            const segments = target.slice(3).split("/");
            if (segments.some(segment => !segment || segment === "." || segment === ".."))
                throw new Error("Invalid repository link: " + target);
            return "](" + repositoryFiles + "/" + segments.map(encodeURIComponent).join("/") + fragment + ")";
        }
        return original;
    });
}

const [source, checkout, repositoryFiles] = process.argv.slice(2);
if (!source || !checkout || !repositoryFiles?.startsWith("https://"))
    throw new Error("Usage: node sync-wiki.mjs <Wiki directory> <wiki checkout> <repository blob URL>");

const pages = new Set((await readdir(source)).filter(name => name.endsWith(".md")).sort());
if (!pages.has("Home.md") || [...pages].some(name => !pageName.test(name)))
    throw new Error("Wiki requires Home.md and URL-safe Markdown filenames");

const manifestPath = join(checkout, manifest);
const previous = await isFile(manifestPath) ? JSON.parse(await readFile(manifestPath, "utf8")) : [];
if (!Array.isArray(previous) || previous.some(name => typeof name !== "string" || !pageName.test(name)))
    throw new Error("Invalid wiki manifest");

const rendered = new Map();
for (const name of pages) {
    const input = join(source, name);
    if (!await isFile(input)) throw new Error("Missing wiki page: " + name);
    rendered.set(name, wikiMarkdown(await readFile(input, "utf8"), pages, repositoryFiles));
}

const removed = new Set();
for (const name of previous) {
    if (!pages.has(name) && await isFile(join(checkout, name))) removed.add(name);
}
for (const name of rendered.keys()) await isFile(join(checkout, name));

for (const [name, content] of rendered) await writeFile(join(checkout, name), content, "utf8");
for (const name of removed) await unlink(join(checkout, name));
await writeFile(manifestPath, JSON.stringify([...pages], null, 2) + "\n", "utf8");
console.log("Prepared " + pages.size + " wiki pages");
