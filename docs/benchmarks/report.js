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
    addAndRemove: "Ajout et retrait d’un effet",
    readDerived: "Lecture dérivée avec cache",
    capacityChange: "Changement de capacité et ajustement de la ressource",
    atomicCosts: "Consommation atomique de deux ressources puis restauration",
    updatePopulation: "Simulation de 1 000 entités · pas de 16 ms",
    refreshDeadline: "Renouvellement d’une échéance",
    expireDeadline: "Application et expiration d’un effet",
    eightWrites: "Notifications · huit écritures",
    drainCommands: "File de 32 commandes et publication de la vue",
    idlePublication: "Pas à vide · publication sans lecteur",
    encodeSnapshot: "Encodage d’une sauvegarde HERC",
    decodeSnapshot: "Décodage d’une sauvegarde HERC",
    restoreSnapshot: "Restauration d’une sauvegarde",
    readDelta: "Écriture et export différentiel",
    attachFiveKeys: "Rattachement et détachement avec cinq valeurs",
    publishConcurrentBatch: "Admission concurrente et publication de 128 commandes"
};
const deliveryLabels = {none: "Sans abonné", unrelated: "Autre clé", target: "Clé ciblée",
    final: "Lot final", all: "Lot exhaustif"};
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
        threshold: value => `Seuil de compactage de ${value} entrées`,
        delivery: value => deliveryLabels[value] ?? value,
        future: value => value === "true" ? "Avec résultat" : "Sans résultat",
        threadMode: value => value === "COMMAND_QUEUE" ? "Avec file" : "Sans file",
        owners: value => value === "1" ? "1 entité" : number.format(value) + " entités",
        changedKeys: value => number.format(value) + (value === "1" ? " clé modifiée" : " clés modifiées"),
        definitions: value => number.format(value) + " définitions",
        producers: value => number.format(value) + (value === "1" ? " producteur" : " producteurs"),
        effects: value => `${value} effet(s)`,
        shape: value => ({ chain: "Chaîne", diamond: "Diamant" })[value] ?? value,
        invalidationPercent: value => `${value} % de lectures après invalidation`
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
    const percentiles = Object.entries(metric.scorePercentiles ?? {}).filter(([percent, score]) =>
        [50, 95, 99].includes(Number(percent)) && Number.isFinite(score));
    if (percentiles.length) {
        const summary = cell(container, "p", percentiles.map(([percent, score]) =>
            "p" + Number(percent) + " " + formatted(score, metric.scoreUnit)).join(" · "));
        summary.className = "sample-summary";
    }
    const samples = [];
    for (const [fork, values] of (metric.rawData ?? []).entries()) {
        if (!Array.isArray(values)) continue;
        values.forEach((value, iteration) => {
            if (Number.isFinite(value)) samples.push({ fork, iteration, value });
        });
    }
    if (samples.length === 0) {
        cell(container, "p", "Aucune mesure par itération dans ce fichier.");
        return;
    }
    const max = samples.reduce((largest, sample) => Math.max(largest, sample.value), 0);
    const sorted = samples.map(item => item.value).sort((a,b) => a - b);
    const middle = Math.floor(sorted.length / 2);
    const median = (sorted[middle] + sorted[sorted.length - 1 - middle]) / 2;
    const summary = cell(container, "p", sorted.length + " mesures · médiane " + formatted(median, metric.scoreUnit)
        + " · plage de " + formatted(sorted[0], metric.scoreUnit) + " à " + formatted(max, metric.scoreUnit));
    summary.className = "sample-summary";
    for (const { fork, iteration, value } of samples) {
        if (iteration === 0) {
            const values = samples.filter(sample => sample.fork === fork);
            const mean = values.reduce((total, sample) => total + sample.value, 0) / values.length;
            cell(container, "p", "JVM " + (fork + 1) + " · moyenne " + formatted(mean, metric.scoreUnit)).className = "fork";
        }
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

function protocol(run, omit) {
    const params = Object.entries(run.params ?? {}).filter(([key]) => key !== omit);
    return JSON.stringify([run.benchmark, params.sort(), run.mode, run.primaryMetric.scoreUnit,
        run.vmName, run.vmVersion, run.jvmArgs, run.jmhVersion, run.threads, run.forks,
        run.warmupIterations, run.warmupTime, run.measurementIterations, run.measurementTime]);
}

function publicationVariant(run) {
    if (run.source === "incremental.json") return "Après";
    if (run.source === "publication.json" ||
            (run.source === "notification.json" && run.benchmark.endsWith(".drainCommands"))) return "Avant";
    return "";
}

function refreshComparison() {
    const ids = [...phases.keys()].sort((a,b) => a - b);
    const options = ids.map(id => [String(id), "Phase " + id]);
    setOptions(get("baseline"), options, get("baseline").value || String(ids[0]));
    setOptions(get("target"), options, String(ids.at(-1)));
    const measures = new Map([["primary", "Temps ou débit JMH"], ["gc.alloc.rate.norm", "Octets par opération"]]);
    const names = {"gc.alloc.rate": "Débit d’allocation", "gc.count": "Collectes mémoire", "gc.time": "Temps de collecte"};
    const grouped = new Map();
    for (const id of ids) {
        for (const run of phases.get(id)) {
            for (const name of Object.keys(run.secondaryMetrics ?? {})) {
                if (!measures.has(name)) measures.set(name, names[name] ?? name);
            }
            const signature = protocol(run) + (/^control-[ab]\.json$/.test(run.source) ? run.source : "")
                + publicationVariant(run);
            let rows = grouped.get(signature);
            if (!rows) grouped.set(signature, rows = []);
            let row = rows.find(candidate => !candidate.has(id));
            if (!row) rows.push(row = new Map());
            row.set(id, run);
        }
    }
    comparison.length = 0;
    const control = group => Number(/^control-[ab]\.json$/.test(group.values().next().value.source));
    comparison.push(...[...grouped.values()].flat().sort((a,b) => b.size - a.size || control(a) - control(b)));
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

function guidance(measure, run) {
    if (measure === "gc.alloc.rate.norm") return "↓ Moins d’octets alloués par opération réduit la pression sur la mémoire. Les valeurs proches de zéro peuvent refléter le bruit de mesure.";
    if (measure === "gc.alloc.rate") return "Le débit d’allocation dépend aussi du nombre d’opérations par seconde. Pour comparer le coût d’un appel, préférez les octets par opération.";
    if (measure === "gc.count") return "Nombre de collectes de mémoire pendant le test. La durée du test et la taille du tas influencent cette mesure.";
    if (measure === "gc.time") return "Temps total consacré aux collectes mémoire. À travail égal, moins de temps est préférable.";
    if (measure !== "primary") return "Consultez l’unité et les conditions du test avant de comparer.";
    if (run.mode === "thrpt") return "↑ Plus le débit est élevé, plus la JVM réalise d’opérations par unité de temps.";
    return "↓ Plus le temps est court, plus l’opération est rapide. Le signe ± indique la marge JMH à 99,9 %.";
}

function drawChart(container, series, title, hint, from, to) {
    container.replaceChildren();
    cell(container, "h3", title);
    cell(container, "p", hint).className = "muted";
    const max = Math.max(0, ...series.map(([, metric]) => metric.score));
    for (const [id, metric] of series) {
        const row = cell(container, "div", "");
        row.className = "plot-row";
        if (id === from) row.classList.add("reference");
        if (id === to) row.classList.add("destination");
        cell(row, "span", typeof id === "number" ? "Phase " + id : id);
        const track = cell(row, "div", "");
        track.className = "track";
        const bar = cell(track, "div", "");
        bar.className = "bar";
        bar.style.width = (max > 0 ? 100 * metric.score / max : 0) + "%";
        const value = cell(row, "span", precision.format(metric.score));
        if (Number.isFinite(metric.scoreError)) cell(value, "small", "± " + precision.format(metric.scoreError));
    }
}

const dimensions = {
    producers: ["Producteurs concurrents", "Une opération envoie 128 commandes, vide la file et publie l’état. Le p95 et le p99 figurent dans le détail.", ""],
    definitions: ["Définitions dans le registre", "Chaque entité reçoit cinq valeurs. Le nombre de définitions enregistrées varie selon la barre.", ""],
    changedKeys: ["Clés modifiées", "Une opération inclut les écritures et l’export du delta d’une entité de 16 valeurs.", ""],
    entities: ["Entités sauvegardées", "Une opération couvre l’ensemble des entités du scénario, avec 16 valeurs par entité.", ""],
    threadMode: ["Mode de concurrence", "Pas à vide sans lecteur. Avant, toutes les vues étaient reconstruites. Après, seules les entités modifiées publient une nouvelle vue.", ""],
    delivery: ["Type de notification", "Chaque barre couvre huit écritures. Les lots regroupent la livraison des événements à la fin des huit écritures.", ""],
    future: ["Résultat asynchrone", "Chaque lot traite 32 commandes sur un seul thread, avant et après le passage à la publication sélective des vues.", ""],
    effects: ["Nombre d’effets", "Chaque barre correspond à un nombre d’effets actifs.", " effets"],
    invalidationPercent: ["Taux d’invalidation", "À 0 %, toutes les lectures utilisent le cache. À 10 %, une lecture sur dix inclut une écriture et un recalcul. À 100 %, chaque lecture les inclut.", " %"],
    activePercent: ["Part active", "Chaque barre représente le travail pour le lot entier selon la part d’entités actives.", " %"],
    threshold: ["Seuil de compactage", "Le seuil est le nombre minimal d’entrées obsolètes avant de nettoyer la file.", ""]
};

function renderCharts() {
    const group = comparison[Number(get("plot").value)];
    if (!group || get("charts").hidden) return;
    const first = group.values().next().value;
    const from = Number(get("baseline").value);
    const to = Number(get("target").value);
    const secondary = get("measure").value === "primary" ? "gc.alloc.rate.norm" : get("measure").value;
    let dimension = Object.keys(dimensions).find(key => first.params?.[key] != null &&
        (key !== "entities" || first.benchmark.includes(".SnapshotBenchmarks.")));
    if (dimension) {
        const sameTest = phases.get(group.keys().next().value);
        if (!sameTest.some(run => run.params?.[dimension] != null &&
                run.params[dimension] !== first.params[dimension] && protocol(run, dimension) === protocol(first, dimension)))
            dimension = null;
    }
    const axis = get("axis");
    const axes = [["phase", "Phase du moteur"]];
    get("axis-control").hidden = !dimension || group.size === 1;
    if (dimension) {
        const label = dimensions[dimension][0];
        for (const id of group.keys()) axes.push([String(id), label + " · phase " + id]);
    }
    const preferred = axis.dataset.dimension === dimension ? axis.value : "phase";
    axis.dataset.dimension = dimension ?? "";
    setOptions(axis, axes, dimension && group.size === 1 ? axes[1][0] : preferred);
    const byParameter = axis.value !== "phase";
    const phase = Number(axis.value);
    const runs = byParameter ? phases.get(phase)
        .filter(run => run.params?.[dimension] != null && protocol(run, dimension) === protocol(first, dimension))
        .sort((a, b) => {
            if (dimension === "delivery")
                return Object.keys(deliveryLabels).indexOf(a.params.delivery) - Object.keys(deliveryLabels).indexOf(b.params.delivery);
            if (dimension === "threadMode" || dimension === "future")
                return a.params[dimension].localeCompare(b.params[dimension]) ||
                    Number(publicationVariant(a) === "Après") - Number(publicationVariant(b) === "Après");
            return Number(a.params[dimension]) - Number(b.params[dimension]);
        })
        .map(run => [dimension === "delivery" || dimension === "future" || dimension === "threadMode"
            ? (publicationVariant(run) ? publicationVariant(run) + " · " : "") + describeParameters({[dimension]: run.params[dimension]})
            : run.params[dimension] + (dimension === "effects" &&
            Number(run.params.effects) === 1 ? " effet" : dimensions[dimension][2]), run])
        : [...group];
    const primary = runs.map(([id, run]) => [id, run.primaryMetric]);
    const extra = runs.map(([id, run]) => [id, run.secondaryMetrics?.[secondary]])
        .filter(([, m]) => Number.isFinite(m?.score));
    const title = first.mode === "thrpt" ? "Débit" : "Temps moyen";
    const highlighted = byParameter ? runs.find(([, run]) => run === group.get(phase))[0] : to;
    drawChart(get("time-chart"), primary, title + " · " + first.primaryMetric.scoreUnit,
        guidance("primary", first), from, highlighted);
    const extraTitle = secondary === "gc.alloc.rate.norm" ? "Mémoire allouée" : get("measure").selectedOptions[0].text;
    const right = get("memory-chart");
    right.hidden = !extra.length;
    if (extra.length) drawChart(right, extra, extraTitle + " · " + extra[0][1].scoreUnit,
        guidance(secondary, first), from, highlighted);

    const a = group.get(from)?.primaryMetric;
    const b = group.get(to)?.primaryMetric;
    let message = "Choisissez deux phases disposant d’une mesure pour ce test.";
    if (byParameter) message = "Phase " + phase + " · " + dimensions[dimension][1]
        + " La configuration choisie apparaît en vert.";
    else if (group.size === 1) message = "Une seule phase contient cette configuration. Il manque une seconde mesure comparable.";
    else if (a && b && from !== to) {
        const delta = a.score ? 100 * (b.score / a.score - 1) : NaN;
        const change = Number.isFinite(delta) ? " (" + (delta > 0 ? "+" : "") + number.format(delta) + " %)" : "";
        message = "Phase " + from + " → phase " + to + " · " + title + " de " +
            formatted(a.score, a.scoreUnit) + " à " + formatted(b.score, b.scoreUnit) + change + ". ";
        if (![a.scoreError, b.scoreError].every(Number.isFinite))
            message += "Marge indisponible pour au moins une phase. L’écart reste indicatif.";
        else if (Math.abs(b.score - a.score) <= a.scoreError + b.scoreError)
            message += "Les intervalles se chevauchent. Ces mesures seules ne permettent pas de trancher.";
        else message += "Les intervalles JMH sont séparés. Vérifiez que la charge de la machine était comparable.";
    }
    get("interpretation").textContent = message;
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
    const plots = [];
    let count = 0;
    for (const [index, group] of comparison.entries()) {
        const first = group.values().next().value;
        const name = testName(first.benchmark);
        const control = /^control-([ab])\.json$/.exec(first.source);
        const description = describeParameters(first.params) +
            (publicationVariant(first) ? " · " + publicationVariant(first) + " optimisation" : "") +
            (control ? " · Contrôle " + control[1].toUpperCase() + " · 8 mesures" : "") +
            (first.source === "optimization.json" ? " · Comparaison du codec et des deltas · 14 mesures" : "") +
            (first.params?.invalidationPercent != null
            ? " · " + first.forks + " JVM × " + first.measurementIterations + " mesures" : "");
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
        plots.push([String(index), name + " · " + description]);
        const label = cell(tr, "th", "");
        const show = cell(label, "button", name);
        show.onclick = () => {
            get("plot").value = String(index);
            renderCharts();
            get("charts").scrollIntoView();
        };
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
        const noise = pair && measure === "gc.alloc.rate.norm" && a.score < 0.01 && b.score < 0.01;
        const delta = pair && a.score !== 0 && !noise ? 100 * (b.score / a.score - 1) : NaN;
        const change = cell(tr, "td", noise ? "≈ 0 o/op" : Number.isFinite(delta)
            ? (delta > 0 ? "+" : "") + precision.format(delta) + " %" : "—");
        const direction = measure === "primary" && first.mode === "thrpt" ? 1 : -1;
        if (delta && ["primary", "gc.alloc.rate.norm"].includes(measure)) {
            const uncertain = measure === "primary" && (![a.scoreError, b.scoreError].every(Number.isFinite)
                || Math.abs(b.score - a.score) <= a.scoreError + b.scoreError);
            const text = direction * delta > 0 ? "Favorable" : "Défavorable";
            cell(change, "small", uncertain ? "Incertain" : measure === "gc.alloc.rate.norm"
                ? (delta < 0 ? "Moins alloué" : "Plus alloué") : text);
        }
        body.append(tr);
    }
    setOptions(get("plot"), plots, get("plot").value);
    get("charts").hidden = !plots.length;
    get("reading").textContent = plots.length ? guidance(measure, comparison[plots[0][0]].values().next().value) : "";
    renderCharts();
    get("count").textContent = count + (count === 1 ? " mesure" : " mesures") + " · " +
        body.children.length + (body.children.length === 1 ? " configuration" : " configurations");
    if (!count) cell(cell(body, "tr", ""), "td", "Aucune mesure correspondante.").colSpan = ids.length + 2;
}

get("plot").addEventListener("change", renderCharts);
get("axis").addEventListener("change", renderCharts);
for (const id of ["query", "measure", "baseline", "target", "shared"])
    get(id).addEventListener("input", renderComparison);
refreshPhases(Math.max(...phases.keys()));
