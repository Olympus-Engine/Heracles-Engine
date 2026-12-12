"use strict";

// Extraits des quatre fichiers JMH sous phase-0/, intégrés pour fonctionner en file://.
const referenceResults = [
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.LifecycleBenchmarks.createAndDestroyProfile","params":{"entities":"1000","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":700.3073742648344,"scoreUnit":"ns/op","scoreError":107.94571480330784,"rawData":[[719.6868176306938,697.2386385960317,693.5392620148119],[679.1626158532633,649.2580713267988,762.9588401674065]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":968.0094876328877}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.directValue","params":{"entities":"1000","order":"sequential","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":4.2163613496103745,"scoreUnit":"ns/op","scoreError":4.326679386926005,"rawData":[[3.3762445292640977,2.9648000475378686,2.888738402738561],[6.845857145199639,5.177974476268163,4.04455349665392]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.000056926284984124275}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.directValue","params":{"entities":"1000","order":"random","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":3.522856643555107,"scoreUnit":"ns/op","scoreError":0.48994297031169803,"rawData":[[3.7463403429393236,3.2511588780525034,3.4018969163487376],[3.5558434265403673,3.5469325809031935,3.6349677165465146]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.000047333018327028496}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.listByUuid","params":{"entities":"1000","order":"sequential","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":7559.654953814151,"scoreUnit":"ns/op","scoreError":12125.296822056609,"rawData":[[4050.059739973903,9938.251579956563,15332.635796972396],[5611.663540741229,5586.237634644977,4839.081430595831]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.1011690191537188}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.listByUuid","params":{"entities":"1000","order":"random","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":4530.03261198918,"scoreUnit":"ns/op","scoreError":596.2072981798786,"rawData":[[4246.0551843069625,4546.240341730008,4382.112978839131],[4476.626243238527,4692.614191218469,4836.546732601982]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.06109919782774776}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.missingListByUuid","params":{"entities":"1000","order":"sequential","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":16543.834877039168,"scoreUnit":"ns/op","scoreError":16647.226620041587,"rawData":[[17958.230357964807,26273.463958663735,19730.51257439048],[11252.928321678322,11504.29861692736,12543.575432610285]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":24.223122072187426}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.missingListByUuid","params":{"entities":"1000","order":"random","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":10753.607341022158,"scoreUnit":"ns/op","scoreError":1252.6715537876903,"rawData":[[11170.970548570931,11447.335402201335,10616.37158925224],[10365.137337151615,10436.02538982774,10485.803779129086]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":24.144520352695622}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.missingStatistic","params":{"entities":"1000","order":"sequential","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":379.82612035436586,"scoreUnit":"ns/op","scoreError":129.23072336995773,"rawData":[[313.27588248145696,334.24895804499204,383.77130025296515],[412.1016358264355,427.1256083235442,408.43333719680106]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.00512617545007}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.missingStatistic","params":{"entities":"1000","order":"random","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":637.0114834094207,"scoreUnit":"ns/op","scoreError":539.6024191272032,"rawData":[[914.7423883574653,850.1305181570837,539.5007343681136],[520.5235463007429,474.2313018235206,522.9404114495986]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.00859425295332}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.statisticByUuid","params":{"entities":"1000","order":"sequential","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":397.2381012314855,"scoreUnit":"ns/op","scoreError":490.67298984710015,"rawData":[[691.0914897975739,506.3473312627471,399.0895683181542],[273.2240049044529,253.2412873955188,260.43492571046596]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.00540752317568}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.statisticByUuid","params":{"entities":"1000","order":"random","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":538.4193115890217,"scoreUnit":"ns/op","scoreError":559.8625446615274,"rawData":[[426.6812009070173,336.92037293587475,328.0641511706423],[653.1819528062462,691.7089336343264,793.959258080023]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.00727264644414}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.UpdateBenchmarks.updateActiveValues","params":{"activePercent":"1","entities":"1000","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":1344.4073855597364,"scoreUnit":"ns/op","scoreError":2254.816168675503,"rawData":[[1057.57831611325,927.5076157252163,990.6537273964764],[1041.0086453568172,2982.3262778273,1067.3697309393594]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":2160.0181604523655}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.UpdateBenchmarks.updateActiveValues","params":{"activePercent":"10","entities":"1000","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":21368.431917410708,"scoreUnit":"ns/op","scoreError":16188.637274096509,"rawData":[[14225.669973452565,15891.725981412987,29389.86698785086],[19840.752959441103,24126.100628930817,24736.47497337593]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":20800.284480639988}}},
    {"source":"nominal.json","benchmark":"fr.olympus.heracles.benchmarks.UpdateBenchmarks.updateActiveValues","params":{"activePercent":"100","entities":"1000","profile":"homogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":2,"warmupIterations":3,"warmupTime":"500 ms","measurementIterations":3,"measurementTime":"500 ms","primaryMetric":{"score":232296.31037100838,"scoreUnit":"ns/op","scoreError":79237.07279475748,"rawData":[[208399.5522995523,221857.44866754042,222251.9843000436],[217557.2758037225,236890.5545112782,286821.04664391355]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208003.16916728485}}},
    {"source":"scale-100.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.directValue","params":{"entities":"100","order":"random","profile":"heterogeneous","statistics":"10"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":2.944018981669223,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[2.9028755321116386,2.9851624312268075]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.0000775491961261756}}},
    {"source":"scale-100.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.listByUuid","params":{"entities":"100","order":"random","profile":"heterogeneous","statistics":"10"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":328.6988027573095,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[336.64215982651734,320.75544568810176]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.008780256803327018}}},
    {"source":"scale-100.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.statisticByUuid","params":{"entities":"100","order":"random","profile":"heterogeneous","statistics":"10"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":144.860389826707,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[159.75095574994583,129.96982390346818]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.0037926412958}}},
    {"source":"scale-10000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.directValue","params":{"entities":"10000","order":"random","profile":"heterogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":8.006751970887745,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[8.138253685668612,7.8752502561068765]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.00021131622081615623}}},
    {"source":"scale-10000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.listByUuid","params":{"entities":"10000","order":"random","profile":"heterogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":275171.29279847955,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[172845.24438573315,377497.341211226]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":7.372486043602887}}},
    {"source":"scale-10000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.statisticByUuid","params":{"entities":"10000","order":"random","profile":"heterogeneous","statistics":"20"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":804.161719653692,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[855.2833391874487,753.0401001199353]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.0212128677485}}},
    {"source":"scale-100000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.directValue","params":{"entities":"100000","order":"random","profile":"heterogeneous","statistics":"64"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":30.927305215683806,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[29.474088592744586,32.380521838623025]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":0.0008179715950701967}}},
    {"source":"scale-100000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.listByUuid","params":{"entities":"100000","order":"random","profile":"heterogeneous","statistics":"64"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":4542649.166666666,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[4808360,4276938.333333333]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":120.9939393939394}}},
    {"source":"scale-100000.json","benchmark":"fr.olympus.heracles.benchmarks.ReadBenchmarks.statisticByUuid","params":{"entities":"100000","order":"random","profile":"heterogeneous","statistics":"64"},"jmhVersion":"1.37","mode":"avgt","vmName":"OpenJDK 64-Bit Server VM","vmVersion":"21.0.8+9-LTS","jvmArgs":["-Xms1g","-Xmx1g","-XX:+UseG1GC"],"threads":1,"forks":1,"warmupIterations":2,"warmupTime":"250 ms","measurementIterations":2,"measurementTime":"250 ms","primaryMetric":{"score":1377.2566712418356,"scoreUnit":"ns/op","scoreError":"NaN","rawData":[[1225.8284196447073,1528.6849228389638]]},"secondaryMetrics":{"gc.alloc.rate.norm":{"score":208.03639775671553}}}
];

// Extraits de la campagne comparable sous phase-1/.
const phaseOneResults = [];

const benchmarkNames = {
    directValue: "Lecture par référence directe",
    statisticByUuid: "Recherche d’une statistique par UUID",
    missingStatistic: "Recherche d’une statistique absente",
    listByUuid: "Recherche de la liste par UUID",
    missingListByUuid: "Recherche de la liste pour un UUID inconnu",
    createAndDestroyProfile: "Création et destruction d’un profil",
    updateActiveValues: "Mise à jour des valeurs actives"
};
const phases = new Map([[0, referenceResults], [1, phaseOneResults]]);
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

function describeParameters(params) {
    const descriptions = {
        entities: value => `${number.format(value)} entités`,
        statistics: value => `${number.format(value)} statistiques`,
        profile: value => ({ homogeneous: "Profil homogène", heterogeneous: "Profil hétérogène" })[value] ?? `Profil ${value}`,
        order: value => ({ random: "Aléatoire", sequential: "Séquentiel" })[value] ?? value,
        activePercent: value => `${number.format(value)} % actives`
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
    if (referenceResults.includes(run) || phaseOneResults.includes(run)) {
        entries.push(["Machine", "Intel Core i7-8565U · Windows 11 Pro x64 · 15,8 Gio"]);
    }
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
    get("source").textContent = run.source;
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
            source: file.name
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
refreshPhases(0);
