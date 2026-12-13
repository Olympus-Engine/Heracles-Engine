const benchmarkNames = {
    directValue: "Lecture par référence directe",
    statisticByUuid: "Recherche d’une statistique par UUID",
    missingStatistic: "Recherche d’une statistique absente",
    listByUuid: "Recherche de la liste par UUID",
    missingListByUuid: "Recherche de la liste pour un UUID inconnu",
    createAndDestroyProfile: "Création et destruction d’un profil",
    updateActiveValues: "Mise à jour des valeurs actives",
    readKey: "Lecture par clé", readUuid: "Lecture UUID et clé", readString: "Lecture par identifiant",
    writeKey: "Écriture par clé", writeUuid: "Écriture UUID et clé", writeString: "Écriture par identifiant",
    cachedAttachDetach: "Rattachement et retrait avec cache",
    uncachedAttachDetach: "Rattachement et retrait sans cache",
    reconcile: "Changement de profil",
    readEffective: "Lecture effective", writeAndRead: "Écriture de base puis lecture effective",
    addAndRemove: "Ajout et retrait d’un effet"
};
const phases = new Map(benchmarkResults);
const number = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 2 });
const get = id => document.getElementById(id);
const phaseSelect = get("phase");
const benchmarkSelect = get("benchmark");
const scenarioSelect = get("scenario");
let scenarios = [];

function testName(benchmark) {
    const method = benchmark.split(".").at(-1);
    return Object.hasOwn(benchmarkNames, method) ? benchmarkNames[method] : method;
}

function formatted(value, unit) {
    if (!Number.isFinite(value)) return "Indisponible";
    return `${value > 0 && value < 0.01 ? "< 0,01" : number.format(value)} ${unit}`;
}

function describeParameters(params = {}) {
    const descriptions = {
        entities: value => `${number.format(value)} entités`,
        statistics: value => `${number.format(value)} statistiques`,
        profile: value => ({ homogeneous: "Profil homogène", heterogeneous: "Profil hétérogène" })[value] ?? `Profil ${value}`,
        order: value => ({ random: "Aléatoire", sequential: "Séquentiel" })[value] ?? value,
        activePercent: value => `${number.format(value)} % actives`,
        effects: value => `${value} effet(s)`
    };
    const labels = [...new Set([...Object.keys(descriptions), ...Object.keys(params).sort()])]
        .filter(key => Object.hasOwn(params, key));
    return labels.map(key => Object.hasOwn(descriptions, key)
        ? descriptions[key](params[key])
        : `${key} = ${params[key]}`).join(" · ") || "Sans paramètre";
}

function setOptions(select, options, preferred) {
    select.replaceChildren(...options.map(([value, label]) => new Option(label, value)));
    if (options.some(([value]) => value === preferred)) select.value = preferred;
}

function refreshPhases(preferred) {
    setOptions(phaseSelect, [...phases.keys()].sort((a, b) => a - b).map(phase => [
        String(phase), phase === 0 ? "Phase 0 · 1.2.0" : `Phase ${phase}`
    ]), String(preferred));
    refreshBenchmarks();
    refreshComparison();
}

function refreshBenchmarks() {
    const runs = phases.get(Number(phaseSelect.value));
    const benchmarks = [...new Set(runs.map(run => run.benchmark))];
    benchmarks.sort((a, b) => testName(a).localeCompare(testName(b), "fr"));
    setOptions(benchmarkSelect, benchmarks.map(name => [name, testName(name)]), benchmarkSelect.value);
    refreshScenarios();
}

function refreshScenarios() {
    const runs = phases.get(Number(phaseSelect.value));
    scenarios = runs.filter(run => run.benchmark === benchmarkSelect.value);
    setOptions(scenarioSelect, scenarios.map((run, index) => [
        String(index), `${describeParameters(run.params)} · ${run.source}`
    ]));
    renderResult();
}

function renderSamples(metric) {
    const container = get("samples");
    container.replaceChildren();
    const samples = [];
    for (const [fork, values] of (metric.rawData ?? []).entries()) {
        if (!Array.isArray(values)) continue;
        values.forEach((value, iteration) => {
            if (Number.isFinite(value)) samples.push({ fork, iteration, value });
        });
    }
    if (samples.length === 0) {
        container.textContent = "Aucune mesure par itération dans ce fichier.";
        return;
    }
    const max = samples.reduce((largest, sample) => Math.max(largest, sample.value), 0);
    for (const { fork, iteration, value } of samples) {
        const row = document.createElement("div");
        const label = document.createElement("span");
        const track = document.createElement("div");
        const bar = document.createElement("div");
        const score = document.createElement("span");
        row.className = "sample";
        label.textContent = `Fork ${fork + 1} · Itér. ${iteration + 1}`;
        track.className = "track";
        track.setAttribute("aria-hidden", "true");
        bar.className = "bar";
        bar.style.width = `${max ? 100 * value / max : 0}%`;
        track.append(bar);
        score.textContent = formatted(value, metric.scoreUnit);
        row.append(label, track, score);
        container.append(row);
    }
}

function renderProtocol(run) {
    const entries = [
        ["JMH et mode", [run.jmhVersion, run.mode].filter(Boolean).join(" · ")],
        ["JVM", [run.vmName, run.vmVersion].filter(Boolean).join(" · ")],
        ["Options JVM", run.jvmArgs?.join(" ")],
        ["Threads et forks", `${run.threads ?? "—"} thread(s) · ${run.forks ?? "—"} fork(s)`],
        ["Chauffe", `${run.warmupIterations ?? "—"} × ${run.warmupTime ?? "—"}`],
        ["Mesure", `${run.measurementIterations ?? "—"} × ${run.measurementTime ?? "—"}`]
    ];
    entries.push(["Test", run.benchmark]);
    get("raw").hidden = !run.path;
    if (run.path) get("raw").href = run.path;
    get("protocol").replaceChildren(...entries.flatMap(([label, value]) => {
        const term = document.createElement("dt");
        term.textContent = label;
        const description = document.createElement("dd");
        description.textContent = value || "Indisponible";
        return [term, description];
    }));
}

function renderResult() {
    const run = scenarios[Number(scenarioSelect.value)];
    const metric = run.primaryMetric;
    get("source").textContent = `Phase ${phaseSelect.value} · ${run.source}`;
    get("result-title").textContent = testName(run.benchmark);
    get("parameters").textContent = describeParameters(run.params);
    get("score-label").textContent = run.mode === "avgt" ? "Temps moyen" : "Score JMH";
    get("score").textContent = formatted(metric.score, metric.scoreUnit);
    get("error").textContent = Number.isFinite(metric.scoreError)
        ? `± ${formatted(metric.scoreError, metric.scoreUnit)}` : "Indisponible";
    const allocation = run.secondaryMetrics?.["gc.alloc.rate.norm"];
    get("allocation").textContent = formatted(allocation?.score, "o/op");
    renderSamples(metric);
    renderProtocol(run);
}

async function readRuns(file) {
    const data = JSON.parse((await file.text()).replace(/^\uFEFF/, ""));
    if (!Array.isArray(data) || data.length === 0) throw new Error("Liste de résultats JMH attendue.");
    return data.map(run => {
        if (typeof run?.benchmark !== "string" || !run.benchmark.trim()
            || !Number.isFinite(run.primaryMetric?.score) || typeof run.primaryMetric.scoreUnit !== "string") {
            throw new Error("Résultat JMH invalide.");
        }
        return {
            ...run,
            params: Object.fromEntries(Object.entries(run.params ?? {}).map(([key, value]) => [key, String(value)])),
            jvmArgs: Array.isArray(run.jvmArgs) ? run.jvmArgs : [],
            primaryMetric: {
                ...run.primaryMetric,
                rawData: Array.isArray(run.primaryMetric.rawData) ? run.primaryMetric.rawData : []
            },
            source: file.name, path: null
        };
    });
}

get("import-form").addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    const phase = Number(get("phase-number").value);
    const files = [...get("files").files];
    if (!Number.isSafeInteger(phase) || phase < 1 || files.length === 0) return;
    const status = get("import-status");
    const button = form.querySelector("button");
    button.disabled = true;
    status.textContent = "Chargement…";
    try {
        const groups = await Promise.all(files.map(async file => {
            try {
                return await readRuns(file);
            } catch (error) {
                throw new Error(`${file.name} — ${error.message}`);
            }
        }));
        const runs = groups.flat();
        phases.set(phase, runs);
        refreshPhases(phase);
        status.textContent = `Phase ${phase} chargée · ${runs.length} configuration(s).`;
        form.reset();
    } catch (error) {
        status.textContent = `Impossible de charger les résultats. ${error.message}`;
    } finally {
        button.disabled = false;
    }
});

phaseSelect.addEventListener("change", refreshBenchmarks);
benchmarkSelect.addEventListener("change", refreshScenarios);
scenarioSelect.addEventListener("change", renderResult);

const comparison = [];
const precision = new Intl.NumberFormat("fr-FR", {maximumSignificantDigits: 6});

function refreshComparison() {
    const ids = [...phases.keys()].sort((a,b) => a - b);
    const options = ids.map(id => [String(id), "Phase " + id]);
    setOptions(get("baseline"), options, get("baseline").value || String(ids[0]));
    setOptions(get("target"), options, String(ids.at(-1)));
    const measures = new Map([["primary", "Score JMH"], ["gc.alloc.rate.norm", "Allocation par opération"]]);
    const grouped = new Map();
    for (const id of ids) {
        for (const run of phases.get(id)) {
            for (const name of Object.keys(run.secondaryMetrics ?? {})) {
                if (!measures.has(name)) measures.set(name, name);
            }
            const signature = JSON.stringify([run.benchmark, Object.entries(run.params ?? {}).sort(),
                run.mode, run.primaryMetric.scoreUnit, run.vmName, run.vmVersion, run.jvmArgs,
                run.jmhVersion, run.threads, run.forks, run.warmupIterations, run.warmupTime,
                run.measurementIterations, run.measurementTime]);
            let rows = grouped.get(signature);
            if (!rows) grouped.set(signature, rows = []);
            let row = rows.find(candidate => !candidate.has(id));
            if (!row) rows.push(row = new Map());
            row.set(id, run);
        }
    }
    comparison.length = 0;
    comparison.push(...[...grouped.values()].flat().sort((a,b) => b.size - a.size));
    setOptions(get("measure"), [...measures], get("measure").value);
    renderComparison();
}

function inspectRun(id, run) {
    phaseSelect.value = String(id);
    refreshBenchmarks();
    benchmarkSelect.value = run.benchmark;
    refreshScenarios();
    scenarioSelect.value = String(scenarios.indexOf(run));
    renderResult();
    get("detail").scrollIntoView();
}

function cell(parent, tag, content) {
    const element = document.createElement(tag);
    element.textContent = content;
    parent.append(element);
    return element;
}

function renderComparison() {
    const ids = [...phases.keys()].sort((a,b) => a - b);
    const query = get("query").value.trim().toLocaleLowerCase("fr");
    const measure = get("measure").value;
    const metric = run => measure === "primary" ? run?.primaryMetric : run?.secondaryMetrics?.[measure];
    const from = Number(get("baseline").value);
    const to = Number(get("target").value);
    const head = document.createElement("tr");
    for (const label of ["Test et configuration", ...ids.map(id => "Phase " + id), "Δ " + from + " → " + to])
        cell(head, "th", label);
    get("columns").replaceChildren(head);
    const body = get("rows");
    body.replaceChildren();
    let count = 0;
    for (const group of comparison) {
        const first = group.values().next().value;
        const name = testName(first.benchmark);
        const description = describeParameters(first.params);
        if (![name, description, first.benchmark].join(" ").toLocaleLowerCase("fr").includes(query)) continue;
        const a = metric(group.get(from));
        const b = metric(group.get(to));
        const pair = Number.isFinite(a?.score) && Number.isFinite(b?.score) && a.scoreUnit === b.scoreUnit;
        if (get("shared").checked && !pair) continue;
        const metrics = ids.map(id => metric(group.get(id)));
        const scores = metrics.map(m => m?.score).filter(Number.isFinite);
        if (!scores.length) continue;
        const max = Math.max(...scores);
        const tr = document.createElement("tr");
        const label = cell(tr, "th", name);
        label.scope = "row";
        cell(label, "small", description + " · " + metrics.find(m => m)?.scoreUnit);
        for (const [i, id] of ids.entries()) {
            const td = cell(tr, "td", "");
            const score = metrics[i]?.score;
            if (!Number.isFinite(score)) {
                td.textContent = "—";
                continue;
            }
            const button = cell(td, "button", precision.format(score));
            const run = group.get(id);
            button.title = run.source + " · " + score + " " + metrics[i].scoreUnit;
            button.style.setProperty("--width", (max > 0 ? 100 * score / max : 0) + "%");
            button.onclick = () => inspectRun(id, run);
            count++;
        }
        const delta = pair && a.score !== 0 ? 100 * (b.score / a.score - 1) : NaN;
        cell(tr, "td", Number.isFinite(delta) ? (delta > 0 ? "+" : "") + number.format(delta) + " %" : "—");
        body.append(tr);
    }
    get("count").textContent = count + " mesures · " + body.children.length + " configurations";
    if (!count) cell(cell(body, "tr", ""), "td", "Aucune mesure correspondante.").colSpan = ids.length + 2;
}

for (const id of ["query", "measure", "baseline", "target", "shared"])
    get(id).addEventListener("input", renderComparison);
refreshPhases(Math.max(...phases.keys()));
