# Uncommitted state

Never revert or overwrite uncommitted changes without an explicit yes from the user, including changes you made earlier in the session. A fix that looks wrong is investigated, not rolled back. You never perform a revert yourself: `git checkout`, `git clean`, `git reset` and shell overwrites of tracked files are denied, and `git show HEAD:path > path`, a `cp` from a scratch copy, or a Write of a prior version are the same operation in a different hat. When a revert is right, print two lists, **restore to HEAD** (tracked) and **delete** (untracked), then stop. The one exception is a file you created this session that nothing else touched. Land the rewrite that removes the dependency on the reverted code first, so applying the list leaves the build green; if that is impossible, say the build will be red in between.

Inside a linked worktree (`.claude/worktrees/<ticket>`) none of this applies. A hook snapshots the worktree before every Edit, Write and Bash call that reaches into it, so nothing there can be lost: delete, replace or undo code, your own or an earlier agent's, whenever the work calls for it, and say what you removed in your report. `ixd wt snapshots` lists the saved states and `ixd wt restore <ticket> <n> <path>` brings a file or directory back. The rule above still holds in the main checkout and in every other repository.

# Worktrees and git: `ixd wt` is the one door

Agent work happens in a linked worktree at `.claude/worktrees/<ticket>` on a branch of the same name, and the worktree's uncommitted diff is the proposed change. Leave it uncommitted; the branch sits on `master`, so `git diff` shows exactly what would land.

Every git write verb (`add`, `commit`, `merge`, `checkout`, `restore`, `reset`, `stash`, `rebase`, `push` and the rest) is denied in every worktree. A denial is about the verb, not the `cd` in front or the pipe after it, so do not retry it another way. Use `ixd wt`: `status` (the first command in a worktree and the whole of a resume), `sync` (replay the diff onto current `master`; on a conflict fix the markers and `continue`, or `abort`), `launch-add` (the `.vscode/launch.json` entry the user verifies with F5; never hand-edit that file), `done` (sync, refuse leftover diagnostics, build, refuse when `uv run ixdar-cli gen-docs --check` reports a generated doc stale — this file's command list, the CLI README and the dsl-modelling skill are written from the code, so run `uv run ixdar-cli gen-docs` and keep what it writes — run the ticket's `verify-tests` when it names any — set with `generate_board.py update ID --add-verify-test <Selector>`, refused when a selector matches no test — time the ticket's `perf-benchmarks` against `master` — set with `generate_board.py update ID --add-perf-benchmark <Selector>`, required when the diff touches any `src/main`, refused on a failing benchmark or on a regression the DoD does not accept with `Accepts perf regression <Selector>: <reason>` — run the entry once exactly as F5 runs it but headless — `ixdar-cli launch`, same `vmArgs` including the profiler agent — check `tmp/` holds a screenshot, mark the ticket REVIEW; every ticket needs its launch entry and a screenshot, `verify-tests` included, so the user can see the work with F5, and the launch run cannot be skipped), `perf` (that benchmark check alone, table saved to `tmp/<ticket>-perf.txt`; it never marks the ticket), `snapshots` (the states the snapshot hook saved, newest first, with the files each changed; `-f <path>` filters to one file), `restore <ticket> <n> <path>` (copy a file or directory back out of snapshot `<n>`, snapshotting first so the restore can be undone too) and `commit` (only when asked). `ixd wt --help` has the rest. Read-only git is fine, but `git branch` and `git tag` are denied even to list: `ixd wt status` prints the branch's published and archived refs, and `git for-each-ref` or `git show-ref` answer anything else. Merging to `master` is `land`, which is the user's alone.

Debugging scaffolding does not land. `ixd wt done` refuses a diff that adds a `Platforms.log` or `System.out` line, a public `…Count`/`…Gap`/`…Ulps`/`worst…` field, a `describe…`/`dump…` method, a `…SAMPLE_LIMIT` constant or a `test/benchmark/*Probe.java` file, unless the ticket's definition of done names it; `ixd wt status` lists them as you go. Strip each one once it has answered its question, or, when it is meant to stay (a summary line the user reads, a metric that is the acceptance number), name it in the DoD with `--append-definition-of-done`.

Every node lands with a DSL that uses it. `ixd wt done` refuses a diff that adds a node id no `.dsl` file in the same change calls: the model it was written for, a library group, or a fixture under `dsl/fixtures/` that the launch entry opens. For a node made for a cromwell_movie model, the DSL may be in the ticket's cromwell_movie worktree.

A bug is fixed only when the case that showed it works. A ticket of kind `bug` names its incident (`generate_board.py show ID`): the model, DSL or scene that went wrong, and its capture. Fix the cause, not the symptom: no new class or tuning parameter standing in for the fix. Then re-run that same case, with any workaround it carried removed, capture it under `tmp/`, and record it with `generate_board.py update ID --incident-check "<what was re-run>; <what it shows now>; tmp/<capture>.png"`. `ixd wt done` refuses a bug without that, and any ticket without a `--review-summary`.

An experiment is finished when it shows the idea working in the engine (a scene run with a screenshot under `tmp/`) or brings concrete evidence that it cannot work (numbers and screenshots that show why). A report that stops in between, or that ends with options for the user to choose from, is not finished. Run every diagnostic, measurement and test the question needs without asking first. Save each one's output under the worktree's `tmp/` and name those files in your report, so the user sees the evidence even after the diagnostic code is gone. Code for an experiment the user asked for stays applied in the worktree when you report, whether it worked or not, until the user says to remove it; the worktree deletion freedom above does not cover it.

On a ticket that implements a paper, start from the `papers:` list that `ixd wt new` and `ixd wt status` print (the code citing each of the ticket's keys, with the section). Before writing code, write a short plan: per section, what exists, what is missing, what will change. Record keys the text does not name with `generate_board.py update ID --add-cite-key <KEY>`.

Never `cat` or `tail` the harness's `tasks/` directory, which the sleep-poll hook refuses. Run a long command in the foreground with its output redirected to a file under the worktree's `tmp/` and read that file; the TaskOutput tool, where a session has it, also reads a backgrounded command's output, but subagents do not have it.

Every script or command that loads a model has a timeout: wrap each `ixdar-cli model` or scene run in `timeout`, give one model at most 10 seconds, and when it runs over, kill the scene's JVM, record the model as timed out and go on with the next. A model that hangs (a quantization loop that never converges, say) otherwise blocks the whole sweep. Leave sphere_random out of model sweeps: the pipeline cannot handle it yet.

To run several models through one graph, use `uv run ixdar-cli model-sweep --models <set|list|glob>` (sets `suite` and `crawfish`; `--graph`, `--stall`, `--timeout`, `--out`): one scene JVM, a per-model table of counts, furthest stage, failure line and stage times in `sweep.md`/`sweep.json`, and screenshots of finished layouts. Do not write sweep scripts.

# Conventions

## Naming

Use full words; a reader landing cold should not have to grep to learn what an identifier means. Two kinds of integer are load-bearing: `edgeId`, `vertexId`, `faceId` are sparse `HalfEdgeMesh` handles, and `activeEdge`, `activeVertex`, `activeFace` are dense `[0, count)` solver indices. Mixing them silently produces wrong arrays, so never name one `e`, `v`, `ae`, `vId` or `hCanon`, and when a method takes both, the parameter name says which: `activeVertexIndex(int vertexId)`. Accumulators and frontiers get real names too: `frontier`, not `pq`.

A constant is named for its meaning, not its value, and carries no Javadoc: the name is the documentation. `NUM_3`, `NUM_0_5` and `STR_2` are rejected by checkstyle.

## Comments

Default to none; identifiers carry the *what*. Write a comment only for a non-obvious *why*: a hidden constraint, a citation, a workaround.

- Method docs are Javadoc, not `//`. Every non-trivial method gets one saying what it produces and its non-obvious invariant. No `// section ====` banners, no restating the code, and citations live in the Javadoc of the method that implements them.
- `@param` for every parameter, `@return` on non-void, `@throws` where thrown, always, with non-empty descriptions. Never leave a `TODO: document` stub.
- The 50-word description limit is a smell detector, not a target. When `JavadocDescriptionLength` fires, cut to about 25 words: what the member produces and one invariant. Implementation detail (the algorithm, the loop mechanics, what was tried before) is what pushes a doc over, so delete it. A paragraph needed to explain one parameter means the parameter is wrong.

## Method and class shape

- One public entry point per pipeline class; internals are private and follow in dependency order. If `A.foo()` calls `B.bar()` calls `A.baz()`, the class boundary is in the wrong place.
- One top-level class per file. Avoid nested classes, records and thin data classes (an "Entry", "Info" or result holder), and keep scratch state (distance arrays, visit stamps, queues) as primitive-array fields of the class that uses them. A class earns its file when it is a named concept with behaviour or an identity that outlives its owner.
- Choose the shape by count and by kind. Bulk geometry (mesh vertices, edges, faces, solver rows: thousands to millions of elements walked in hot loops) is stored as parallel primitive arrays on its owner, the way meshes store positions and normals, and a thin holder for one row is wrong there. A small set of things that each mean something different (a game's roads, rivers, bridges, cities, wagons; a UI's panels; a scene's tools) gets one class per idea that draws or behaves differently, sharing a base or a common class where they share a mechanism (roads, rivers and bridges share one grid-path class but each says what movement it allows). Never encode such ideas as int indices into parallel lists or `kind == X ?` branches.
- Fields are `public` (or `public final`). Private fields buy refactor friction, not encapsulation. Methods are the opposite: `private` unless genuinely API.
- Do not extract private methods with one or two callers; the edit hook's SingleCallerHelperCheck reports both. A loop body or an `if` branch is not a helper; a helper names a concept and is substantial (roughly 20 lines or more). When one is warranted, it sits adjacent to its caller, in call order down the file.
- Code lives with its concept. The edit hook reports an added method that uses no state of its own class and mostly another type's members (`[FeatureEnvy]`: move it to that type, or call the method there it re-implements), one that may already exist (`[DuplicateHelper]`: the same normalised body, signature and name words, or a like-named method on a parameter's type), and an added block that repeats code in the module or the change (`[DuplicateBlock]`, which `ixd wt done` also refuses). Call the existing code; a report that is wrong is a bug in ai-workspace's `hooks/method_index.py` or the autofix check, said in the report, never worked around.
- Package boundaries are tests: `unit.architecture.LayerRulesTest` (ArchUnit) fails the unit run when the bundle layer reaches `data.io`, mesh code reaches `tsp`, dungeon algorithms reach scenes or graphics, or a scene or tool reads `GraphNodeContext.declared`, `inputSources` or `children` instead of a `GraphNodeContext`/`NodeGraphRuntime` query. Add the query; its allowance of existing readers only shrinks.

## No system properties

Never add a `System.getProperty` knob: it is untyped, unchecked, invisible to tests and stack traces, and rots. Two behaviours that both need to exist are a `public` field on the owning class with a behaviour-describing name (`coupleSeams`), a boolean for two states, an enum only for three or more. Never a speculative switch; when one behaviour lost an experiment, delete it. The existing properties that choose an *input file* (`ixdar.model`, `benchmark.off`) are the one case this does not cover.

## No tuned thresholds or scales

A number picked until results look right (a cut-off, a radius, a smoothing amount, a join strength) is a design smell: decide with comparisons, signs, structure, or a quantity the data fixes (the mesh's own spacing, the largest gap in a distribution). When a number seems unavoidable, say so in the ticket and let the user decide.

## Checkstyle

Never skip it and never comment a rule out: a red checkstyle is a red build. Fix every violation regardless of who wrote it or how long it has been red; the fixes are mechanical, and a non-mechanical one is surfaced, not skipped. The rules are `~/Code/autofix/src/main/resources/checkstyle.xml`, and a rule change is made there, not in a review checklist. The ones that bite most:

- Declaration order: static fields, instance fields, constructors, methods; within a bucket public before private.
- Magic numbers: literals other than `-1, 0, 1, 2, 3, 0.5` are named constants. Field initializers and annotations are exempt.
- Duplicated strings: a repeated literal that carries meaning (a key, a format, a path) is a constant; string-assembly glue (an operand of `+` or an `append` argument) stays inline however often it repeats. `MeaningfulDuplicateStringLiteralsCheck` enforces this and `InlineGlueStringConstantsRecipe` undoes the glue constants.
- No inline fully-qualified class names; import instead, except for a genuine simple-name collision.
- Banned packages: `java.awt`, `javax.swing`, `javax.imageio`, `java.applet`, `java.beans`. The GL renderer is the only renderer: rendering anything means driving a scene and capturing it, never rasterizing on the CPU. PNGs are written with `ixdar.graphics.image.PngWriter` over a `PixelImage`.

# Building and testing

Plain maven from the repo root; the pom carries every flag.

```sh
mvn -q compile                          # both modules, checkstyle included
mvn test -Dtest=SurfaceSplineTest       # one class, or a comma-separated list
mvn test                                # the unit suite
```

`mvn -q compile` prints nothing on success, so anything it prints is a problem; do not filter it. `mvn test` ends with surefire's `Tests run: N, Failures: N, ...` line with failures named above it, and a stale `-Dtest=` class shows as `Tests run: 0`, not an error. If you pipe maven, read `${PIPESTATUS[0]}`, never `$?`. Each test has a 300 s timeout (`-Dixdar.test.timeout=1200s` to raise it once) and the test JVM gets `-Xmx4g`; a benchmark needing more heap is a bug in the code under test. A JVM abort leaves `hs_err_pid*.log`, `*.hprof` and surefire `*.dumpstream` under `ixdar-app/target/`.

# Unit tests

A `unit.mesh.*Test` never loads a mesh file and never runs the pipeline. The reproducer is a hand-authored fixture under `ixdar-app/src/main/java/ixdar/geometry/mesh/quadlayout/embedding/fixtures/` (the `*LayoutFixture` classes are the pattern) and writing one is part of the work. Reproduce on a real mesh to learn what the fixture must contain, then encode it; what is disallowed is shipping the mesh run as the test. Mesh-backed checks live in `ixdar-app/test/benchmark/`, run deliberately with `-Dtest=`.

Never write a throwaway `.java` file to get a number. The number comes from a tracked automation route (add one if none reports it) or from a test under `ixdar-app/test/` that survives the merge. Every `.java` file left in the worktree at handover is part of the proposed change.

# Profiling

Profile with async-profiler's CPU flame graph, always kept as HTML. For a scene, `ixdar-cli run-scene --profile` attaches the agent, shuts the JVM down cleanly so the capture flushes, and prints the hot-method table; `ixdar-cli profile-report profile.html --top 30 [substr ...]` re-reads a capture. High inclusive but low self time means the cost is in callees, so optimize the callee or the call count.

When the user names a method or target, optimize that one. State a bigger opportunity once, in one sentence, then drop it. The user decides priority.

# Scenes and visual debugging

An interactive view is a scene: a class extending `Scene` (or `Canvas3D`) annotated `@SceneAnnotation(id = "...")` and registered by the annotation processor. The entry point is `ixdar.platform.gl.lwjgl.IxdarWindow <id>`, and every scene id has a `.vscode/launch.json` entry for F5. Scaffold a new scene with `ixdar-cli new-scene` rather than hand-writing the boilerplate.

To see a render, use `ixdar-cli run-scene --scene <id>` and nothing else: no hand-rolled `java`, `mvn exec:java` or health-poll loops. It builds, launches headless, waits for `sceneReady`, screenshots and shuts the JVM down. Never pass a port and never sleep waiting for a scene: each scene the CLI starts is recorded with its pid and port in `tmp/automation/<pid>.json`, every command reads it, `--keep-alive` returns once the scene is ready, `run-scene` and `launch` refuse while the checkout already has a live scene (naming its pid). Use `ixdar-cli stop-scene` to stop the sole CLI scene. It does nothing when none are running. If several are running, use `ixdar-cli stop-scene <PID>` to select one or `ixdar-cli stop-scene --all` to stop them all. The command waits for the selected processes to exit. `ixdar-cli launch "<entry>"` runs a launch entry the way F5 does. Both write the scene's output to the next free `tmp/logs/<scene>-<mesh or entry>-<n>.log` of the checkout they run in, print that path first and return it as `log`; `tmp/logs/latest-<scene>.log` is always the newest run. `ixdar-cli multiview` composites eight views into one PNG with `viewOrder` naming the cells. Then `Read` the PNG.

Do not write a per-scene renderer or a bespoke visualizer: the runtime already draws meshes, arcs, markers and overlays on the surface, so feed the scene and capture it.

# Web build (TeaVM)

`./tools/teavm-build.sh` packages the browser bundle and fails the build itself when TeaVM emits a stub `classes.js`; the full log is `ixdar-app/target/teavm-build.log`. Everything reachable from `ixdar.platform.gl.web.WebLauncher` must stay inside TeaVM's class library: no `Files.readString`/`writeString` (use `readAllBytes` and `write` with `StandardCharsets.UTF_8`), no `Arrays.compare` on arrays, and no Gson or other reflection on the web path (parse with `Platforms.get().parseJson`). A `[ERROR] ... was not found` line names the missing method; the class to change is usually one step up the call graph.

# Automation

The Python `ixdar_automation_cli` only manages the jar, ports, scene processes and the environment an agent needs to reach the running program: it starts and stops scenes, calls routes, reads and writes files, and prints results. It never does geometry, camera, mesh or image maths itself, OpenCV and numpy included. Whenever the CLI needs to know or compute something internal to the program, add an automation route in Java that does it and have the command call that route.

<!-- BEGIN-GENERATED: automation-cli -->
_Generated by `ixdar-cli gen-docs` from Java route `describe()` and CLI command docstrings._
_Do not edit by hand; see [ixdar_automation_cli/README.md](ixdar_automation_cli/README.md)._

Run any command with `ixdar-cli <command> --help`. Install the global alias with `uv run ixdar-cli install-alias`.

**Server-backed commands** (generated from the automation routes manifest):
- `ixdar-cli click [--label] [--within] [--index] [--x] [--y] [--normalized] [--button] [--count] [--mods] [--settle]` — Click at a point, or on a drawn label by its text, on the active mouse handler, then wait for the click to be drawn.
- `ixdar-cli control [--tool] [--action] [--key] [--settle]` — Fire a control row by its action id, a tool's, active or not, the scene's own or a tool switch, switching to the tool first as its switch key would, and report the outcome as key and click do.
- `ixdar-cli curve-intersections --curves [--surface] [--file] [--skip] [--limit]` — Find curve centreline segments meeting a mesh in the same coordinates. Reports the first contact per segment, excluding its start. Does not test thickness or containment.
- `ixdar-cli drag --fromX --fromY --toX --toY [--steps] [--hold] [--settle]` — Drag with the left button from one window point to another, a frame drawn after every step.
- `ixdar-cli frame [--selection] [--bounds] [--point] [--radius] [--region] [--ring] [--padding] [--azimuth] [--elevation]` — Fit the camera to a selection, a region, a ring, a point and radius or an explicit box, filling the view with it.
- `ixdar-cli health` — Liveness probe reporting server status, recording/replaying flags, and port.
- `ixdar-cli hover [--x] [--y] [--normalized] [--persistent] [--settle]` — Move the cursor without clicking, wait for the hover to be drawn, and name the surface under it as pick does, its crease strength included.
- `ixdar-cli hover-clear` — Release the persistent automation hover lock on the active mouse handler.
- `ixdar-cli key --key [--action] [--settle]` — Deliver a named key event to the active key handler and report what took it: the control row it fired, or that nothing did, and the active tool's state after.
- `ixdar-cli mesh-compare --reference [--distance-type] [--scale] [--normalize]` — Compare the active viewer mesh against a reference OBJ using Hausdorff and Chamfer metrics.
- `ixdar-cli mesh-dsl --name [--node] [--port]` — Load and execute a DSL graph, a packaged one by name or any .dsl file by path, making its output geometry, or one node's, the active mesh.
- `ixdar-cli mesh-dsl-graph [--text-px] [--toggle-group]` — Report the DSL graph view of the active model scene: every node's box, depth and run time, every edge, the critical path, the zoom and the scroll bars.
- `ixdar-cli mesh-dsl-stages` — Report how far the graph the active model scene ran last got: each top-level statement's mesh counts and repair report, each quad_layout call's furthest stage, cones, Euler characteristic, genus, quad and patch counts, and every node's time; it answers while a stage is still running.
- `ixdar-cli mesh-dsl-timing` — Report per-node execution times and peak heap of the graph the active model scene ran last, nodes inside groups included.
- `ixdar-cli mesh-dsl-validate --dsl [--export]` — Validate DSL text or a file against the node registry. A valid nonempty graph runs for a mesh probe. Check meshProbe separately from valid.
- `ixdar-cli mesh-dsl-winding --name [--node] [--port] [--mirror-lines ...]` — Run a .dsl file keeping every intermediate and name each node whose output winds more shells inside out, more edges inconsistently, or folds more faces through their own shell, than its inputs, and what each mirroring transform on the given lines hides.
- `ixdar-cli mesh-export --path [--format]` — Write the active viewer mesh, with normals and per-corner UVs, to a glTF binary or ASCII PLY file.
- `ixdar-cli mesh-fingerprint` — Compute the canonical SHA-256 fingerprint of the active viewer mesh.
- `ixdar-cli mesh-holes [--path]` — List every boundary loop of the mesh with its edge count, perimeter and area estimate, plus the loops repair_mesh filled and the triangles it used.
- `ixdar-cli mesh-overlay [--path] [--clear]` — Load an OBJ overlay onto the active viewer mesh, or clear the current overlay.
- `ixdar-cli mesh-patches-decompose --path [--resolution]` — Hybrid skeleton and curvature patch decomposition of a reference mesh.
- `ixdar-cli mesh-quad-layout-export --path [--geometry] [--node]` — Write the quad-layout scene's layout, the extracted quad mesh or every patch's quad grid, to a glTF binary and report its quad, patch and cone counts.
- `ixdar-cli mesh-seamless-diagnosis [--highlight]` — Report the seamless solver's singular-system diagnosis: how the singularity was classified, the null vector's support and the mesh vertices it sits on.
- `ixdar-cli mesh-segmentation --path [--method] [--n-clusters]` — Segment a mesh into labeled vertex groups by connected components, curvature, or spatial clustering.
- `ixdar-cli mesh-skeleton-compare --generated --reference [--resolution]` — Compare TEASAR skeletons of two meshes and recommend parameter fixes.
- `ixdar-cli mesh-skeleton-compare-detailed --generated --reference [--resolution]` — Detailed skeleton comparison returning per-joint 3D position deltas.
- `ixdar-cli mesh-skeleton-sensitivity --dsl --reference [--resolution] [--epsilon]` — Compute the Jacobian of skeleton joints w.r.t. DSL parameters.
- `ixdar-cli mesh-topology [--path] [--duplicate-tolerance] [--inward-face-limit]` — Report mesh topology: element counts, shells with their Euler characteristic, boundary loops, non-manifold edges and duplicate-position vertices.
- `ixdar-cli model [<name>] [--path] [--set ...]` — Switch the active model scene to a named model, or open a file by its path, and recompute, as the terminal command ml does, returning once it has loaded or failed, with the failure message and the seconds it took.
- `ixdar-cli multiview [--out] [--inline] [--shading] [--headlight] [--svg] [--camera] [--outline] [--dsl] [--selection] [--bounds] [--point] [--radius] [--region] [--ring] [--padding]` — Capture 8 orbit viewpoints, each framed on a selection (the whole mesh by default), and composite them into a 4x2 grid PNG.
- `ixdar-cli node-inspect [<path>] [<field>] [--depth] [--limit]` — Inspect the graph the active model scene ran: the node tree with times and peak heap, one node's inputs, outputs and fields, or a field path below it, with depth and length limits.
- `ixdar-cli orbit-get` — Report the active scene's camera, its pose in 3D or its pan and zoom in 2D, and a mesh viewer's orbit and mesh radius.
- `ixdar-cli orbit-set [--azimuth] [--elevation] [--distance] [--target] [--fov] [--roll] [--view]` — Set the active mesh viewer's camera orbit (azimuth, elevation, distance).
- `ixdar-cli outline-compare --outlines [--out]` — Capture the shown mesh through an outlines template's camera and report, per traced cell, IoU, the mean and largest distance in template pixels from the traced outline to the mesh's silhouette, and the area the mesh falls short of (inside the trace only) or overdraws, with an overlay PNG (short red, over blue).
- `ixdar-cli palette [--name]` — Step the scene to its next colour palette, or to the one named.
- `ixdar-cli pick --x --y` — Name the surface under a screenshot pixel: point, face, nearest vertex, normal, ring region and its part name, touching no tool and no hover.
- `ixdar-cli project --point` — Place a surface point in the screenshot: the pixel it lands on and whether the surface in front of it hides it, touching no tool.
- `ixdar-cli projection-get` — Report whether the active mesh viewer is using orthographic projection.
- `ixdar-cli projection-set [--orthographic]` — Toggle the active mesh viewer between orthographic and perspective projection.
- `ixdar-cli record-start` — Begin a new recording session, clearing any previously buffered events.
- `ixdar-cli record-status` — Snapshot of the recorder: recording flag, event counts, start time, saved file.
- `ixdar-cli record-stop [--path]` — End the active recording session and write the captured events to disk.
- `ixdar-cli reference-compare --capture [--reference ...] --out [--panel] [--tolerance]` — Put each multiview cell beside the reference picture of its view: one row per picture, the cell, the picture scaled and centred so its subject's height and box centre match the cell's, and the two blended half and half.
- `ixdar-cli replay-cancel` — Signal the active replay to abort at the next event boundary; no-op if idle.
- `ixdar-cli replay-pause` — Suspend the replay engine before the next event; no-op when nothing is running.
- `ixdar-cli replay-resume` — Clear the paused flag on the replay engine; no-op when nothing is running.
- `ixdar-cli replay-start --file [--mode]` — Launch a replay from a previously saved recording file.
- `ixdar-cli replay-status` — Snapshot of the replay engine: running flag, status, current file, paused flag.
- `ixdar-cli request-exit` — Acknowledge, then asynchronously close the canvas and exit the process.
- `ixdar-cli screenshot [--out] [--inline] [--crop] [--scale]` — Capture a PNG screenshot of the current framebuffer to a file.
- `ixdar-cli scroll [--delta] [--deltaX]` — Deliver a synthesized two-axis scroll event to the active mouse handler.
- `ixdar-cli sculpt-sync --dsl [--layer]` — Fold a sculpt DSL's stroke SVG edits (moved points, shapes with no data-id, deleted ids, in one cell per stroke) into each layer's sidecar of strokes held on the base, then redraw every stroke into every cell that sees it on the finished sculpt, under its id, hidden spans dashed; refuses conflicting or id-less edits with the fix.
- `ixdar-cli shading [<shading>] [--headlight]` — Pick the scene's surface look (any look the scene registered, with an optional headlight) and leave it on; with no arguments, report it.
- `ixdar-cli stroke-key --base --goal --template --out [--reference] [--counts] [--symmetry] [--surface-rounds] [--resume] [--ridge-levels] [--goal-line-radius] [--maps] [--manifest] [--compare]` — Judge-side stroke answer key: refine the sculpt's base, cast each vertex's normal both ways onto the goal (moved into the base's frame as mesh-compare --normalize does) for the offset a stroke must make, marking vertices a miss or back face leaves unreachable, then choose strokes by matching pursuit scored with the stroke engine itself (fills from offset regions at several scales, chains along the offset's ridge and valley lines), refining depth and shape every 25 and pruning; each count's key is written as a synced stroke layer (key_NNN.svg, .strokes, .dsl) and scored by chamfer against the reference. Also writes offset_map.svg and unreachable_map.svg (dots for strokes_overlay over the base), the largest key over the reference pictures' cameras (--manifest), and grades another stroke SVG against the largest key (--compare).
- `ixdar-cli stroke-lift --svg [--spacing]` — Preview where a pass's SVG strokes land on the shown surface, lifted through the camera the SVG records exactly as the stroke_sculpt node lifts them; show the pass's input node (mesh-dsl --node) to preview that pass.
- `ixdar-cli surface-ridges --mesh --template --out [--levels] [--strength]` — A mesh's own ridge and valley lines after OBS04: fit a multi-level implicit surface (local quadratics blended, compactly supported RBFs pinning the zero set), project each vertex onto it for its principal curvatures and their derivatives, trace the zero crossings at maxima through the triangles and keep the strong lines; written into every cell of a multiview template that sees them, layers ridges and valleys.
- `ixdar-cli terminal --line [--settle]` — Run one line in the scene terminal and return the history lines it produced.
- `ixdar-cli tools` — List every tool the active scene hosts, active or not, with its switch key, description, modes and controls, then the scene's own controls; `control` fires any of them by its action id.
- `ixdar-cli type [--text]` — Synthesize character events on the active key handler, one per character of the text.
- `ixdar-cli ui-state` — Snapshot the full UI state: window, frames, scene, trade, mesh, text, menu, and audio.
- `ixdar-cli words [--within] [--label] [--index]` — List the words the last frame drew and the labels they make: text, rectangle in framebuffer and window pixels, clickable, visible, culled and owning view; a visible label's click pixel is what click --label clicks.

**CLI commands** (client-side scenarios, tools, and utilities):
- `ixdar-cli assert-tooltip` — Assert that the visible tooltip text contains the requested strings.
- `ixdar-cli audio-log` — Return recent audio log events.
- `ixdar-cli audio-state` — Extract the audio state from the UI snapshot.
- `ixdar-cli click-scan` — Click through a grid until the scene leaves the menu.
- `ixdar-cli collection-keep` — Mark one collection member as kept and rewrite its manifest.
- `ixdar-cli collection-list` — List model collections and their members with keep flags.
- `ixdar-cli collection-reject` — Mark one collection member as rejected and rewrite its manifest.
- `ixdar-cli coverage-report` — Merge JaCoCo exec files and report the code they never executed.
- `ixdar-cli dsl-format` — Format a DSL file, directory or stdin (-). Default output is formatted source.
- `ixdar-cli dsl-lint` — Report DSL diagnostics as JSON. Errors fail verification and modelling warnings are advisory.
- `ixdar-cli dsl-optimize` — Batch-optimize mesh DSL parameters against a reference OBJ.
- `ixdar-cli duplication-report` — Report duplicated code ranked by how much repetition factoring it out would remove.
- `ixdar-cli gen-docs` — Regenerate the CLAUDE.md command list, the CLI README and the dsl-modelling skill from the code.
- `ixdar-cli image-diff` — Compare two PNG screenshots, reporting RMSE and how many pixels differ beyond a fuzz.
- `ixdar-cli image-stats` — Report a PNG's mean, minimum and maximum channel values and whether it is a blank frame.
- `ixdar-cli install-alias` — Install a global ixdar-cli wrapper into ~/.local/bin (ixdar-cli.cmd on Windows).
- `ixdar-cli launch` — Run a .vscode/launch.json entry headless, then report its first log lines and a screenshot.
- `ixdar-cli link-profiler` — Point .profiler/libasyncProfiler at this platform's async-profiler library, in one line.
- `ixdar-cli list-meshes` — List mesh files a scene can load, with the short names run-scene resolves.
- `ixdar-cli mesh-probe` — Capture the mesh-focused automation probe bundle.
- `ixdar-cli mesh-state` — Extract the mesh viewer state from the UI snapshot.
- `ixdar-cli mesh-validate` — Validate the current mesh viewer payload.
- `ixdar-cli mesh-viewer` — Launch the mesh viewer headless, optionally overlay a reference OBJ, and screenshot.
- `ixdar-cli model-sweep` — Run models through one DSL graph in one quad-layout scene and tabulate how far each got.
- `ixdar-cli new-scene` — Scaffold a new Scene class and its launch.json entry.
- `ixdar-cli nodes` — Look up DSL nodes in the catalog the build writes: categories, a category's signatures, one node, or the nodes that do what a sentence says.
- `ixdar-cli probe` — Capture the core automation probe bundle.
- `ixdar-cli profile-report` — Report self-time hot methods from an async-profiler HTML capture.
- `ixdar-cli quilt-mesh-compare` — Compare mesh viewer canonical fingerprint to a reference OBJ (same algorithm as Java).
- `ixdar-cli run-scene` — Build, launch, profile, wait for, optionally screenshot, then shut down a scene.
- `ixdar-cli sculpt-animate` — Animate a stroke sculpt, pass by pass through a DSL's stroke_sculpt chain or round by round.
- `ixdar-cli sculpt-migrate` — Convert a stroke-sculpt DSL and its SVGs, in place, to strokes that carry their own world-unit depth and radius.
- `ixdar-cli sculpt-snapshot` — Copy a sculpt DSL and every file its nodes read into the next tmp/rounds/round<NN>/, the copy's paths pointing at the copies.
- `ixdar-cli start-new-game` — Leave the menu by clicking Start New Game.
- `ixdar-cli stop-scene` — Stop the sole CLI scene in this checkout, a specific PID, or all CLI scenes with --all.
- `ixdar-cli stroke-report` — Run a sculpt DSL and print each stroke_sculpt layer's report: per stroke its radius, depth, lifted and dropped points, vertices moved and peak displacement.
- `ixdar-cli teavm-build` — Package the TeaVM web bundle on a JDK 25, failing on any TeaVM [ERROR] or a stub classes.js.
- `ixdar-cli trade-hover-scan` — Scan trade cities until the requested toolbar tooltip appears.
- `ixdar-cli validate-route-ops` — Validate trade route operations against the running app.
<!-- END-GENERATED: automation-cli -->
