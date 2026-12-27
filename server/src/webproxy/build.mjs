import {execFileSync} from 'node:child_process';
import {readFileSync, writeFileSync} from 'node:fs';
import {relative} from 'node:path';
import {fileURLToPath} from 'node:url';
import {build} from 'esbuild';
import {appReplacements} from './patches/app.mjs';

process.chdir(fileURLToPath(new URL('.', import.meta.url)));
const root = 'target/phosphur-1.0.0/dist';
const common = {
    bundle: true,
    platform: 'browser',
    format: 'iife',
    alias: {crypto: './crypto.js'},
};

function applyPatches(...names) {
    const repo = execFileSync('git', ['rev-parse', '--show-toplevel'], {encoding: 'utf8'}).trim();
    const directory = relative(repo, root).replaceAll('\\', '/');
    // Apply a single diff so a rejected hunk leaves both files untouched.
    const input = names.map(name => readFileSync(`patches/${name}.patch`, 'utf8')).join('\n');
    execFileSync('git', ['-c', 'core.autocrlf=false', 'apply', `--directory=${directory}`, '-'], {
        cwd: repo,
        input,
        stdio: ['pipe', 'inherit', 'inherit'],
    });
}

function patchedSource(file, replacements) {
    let source = readFileSync(file, 'utf8');
    for (const [from, to] of replacements) {
        let matches = 0;
        source = source.replaceAll(from, () => {
            matches++;
            return to;
        });
        if (matches !== 1) {
            throw new Error(`Unexpected layout in ${file}: expected one match for ${from}, found ${matches}`);
        }
    }
    return source;
}

const app = `${root}/_astro/App.DMjxRgLA.js`;
const shell = patchedSource(app, appReplacements);
if (shell.includes('new WebSocket(e)') || !shell.includes("fetch('/config'")) {
    throw new Error(`Unexpected health probe in ${app}`);
}

applyPatches('phosphur', 'service-worker');
writeFileSync(app, shell);

await Promise.all([
    build({
        ...common,
        entryPoints: ['client.js'],
        outfile: `${root}/client.js`,
    }),
    build({
        ...common,
        entryPoints: ['server.js'],
        outfile: 'target/wisp.js',
        minify: true,
        legalComments: 'eof',
    }),
]);
