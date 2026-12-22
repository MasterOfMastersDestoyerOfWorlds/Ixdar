# PATCH-129 handover · Quad layout on the II.140 armor

**Last verified worktree** — Ixdar `patch-129`, based on `bb80941e8`, December 20–21, 2026. The proposed changes were uncommitted at handover. “Integrated” below means present in the linked checkout's application source. No landing, remote publication or deployment is implied.

**Where to resume** — Keep the one ordered embedding path. Start with the gauntlet experiment in section 2. Both poses previously passed seamless parameterization and quantization with a diagnostic mesh refinement. That refinement was never generalized into the application. Only the cuffs and ropes were extracted in that experiment. The full gloves have yet to complete layout.

[Experiment tables and individual trials](PATCH-129-experiments.md) accompany this narrative. Both documents are intended to travel with the branch. This reconstruction uses the conversation, 47 dated handoffs, the diff, original experiment reports, harnesses and logs. It covers the identifiable experiments, including failed controls and superseded builds. There is no complete verbatim transcript here. Repeated launches, abandoned commands and runs whose evidence was overwritten cannot all be individually recovered.

## 1. Moving machines

The worktree had 40 changed or new files before these two documents. Verify the proposed change includes new Java classes, tests, the launch entry, generated catalog and both Markdown files. A branch pointing to the base commit alone carries none of the uncommitted work. Use `ixd wt status PATCH-129` on both machines. Preserve the old checkout until the destination has been checked.

The branch does not normally carry ignored `tmp/` data. For a machine transfer, stop writers first. Run the following in the workspace tooling repo, choosing a transfer folder outside the repos on storage accessible to both computers. Use a fresh destination for the export. Inspect the dry run and skipped files.

```text
ixd wt export --ticket PATCH-129 --tmp all --dry-run <transfer-folder>
ixd wt export --ticket PATCH-129 --tmp all <transfer-folder>
ixd wt import <transfer-folder>
ixd wt status PATCH-129
```

Run the first two on the original machine and the last two on the destination. Export can carry other ignored material too. Keep that transfer private. A ticket-scoped export cannot be assumed to include other tickets, the asset repositories, external model corpus, original machine's scene host configuration, transcripts, or snapshot history. Re-resolve repositories with `ixd.paths.repo_home()`. Rebuild locally rather than relying on compiled overlays. Preserve the fixture inputs and relative imports from DSL-89, DSL-88, DSL-70 and the fit references. Check separately for related work under PATCH-132 (storage) and MESH-129 (face provenance).

If space is limited, the highest-value evidence is listed here in priority order. Paths below are relative to the linked checkout. Do not put the ignored tree into the branch wholesale.

| Path under `tmp/` | What would be lost |
|---|---|
| `rolls/ribbon/audit/pleats/long/sector/{shape,mix}/` | Isolated glove and rope probes, field variant, seven splits, full coverage and periodic samplers |
| `rolls/unified/` | Final application logs, saved grids, temporary scene loader, ten native screenshots, gallery `index.html` |
| `rolls/trial/armour/`, `direct/`, `incident/` | Staged DSLs and libraries, original GLB controls, fitted inputs and dependency shipping examples |
| `rolls/production/`, `suite/`, `coverage/*.tsv` | Intermediate and final sweeps, independent controls and Maven logs |
| `rolls/ribbon/`, especially `paired/`, `localridge/`, `timing/` | Path and collapse replays, T. rex quality, individual Newton trials, paired images |
| `rolls/trial/`, `rolls/union/`, `rolls/rim168/`, `rolls/memory/` | Triangle, solver, Boolean and heap experiments |
| `wedge/`, `rolls/candidate/`, `rolls/profile/`, `rolls/labels/` | Field swap, feature guards, tracing controls and tag checks |
| `ixd-handoffs/`, `logs/`, `papers/` | Earlier phase notes, engine logs, local paper extracts |

## 2. Recover the two gauntlet experiments

### What failed and what passed

The open and gripping assemblies each have 180 connected components. The complete unmodified inputs reached the BCE13 injectivity solver and failed in round zero. The open run had 6,049 violated rows and certificate 0.1022, the grip run 4,698 and 0.05340. These agree with the earlier guard-bypass trials. No trace, ordered collapse, periodic extraction or Newton change can affect this earlier failure. A certificate establishes infeasibility of that constraint system. It does not show that the shape has no possible quad layout.

The successful diagnostic used **two interventions at different stages**. The first changes sampling before the field solve. The second changes the placement of a new vertex after solving the field. Both operate on an in-memory triangulation. The DSL and its dimensions stay fixed.

1. Read the staged DSL with its imports and pull `tri.geometry`. The open graph triangulates `ii140_gauntlets.mesh`. The grip graph uses `ii140_gauntlets_grip.mesh` with `grip_right=1.0` and `grip_radius=0.015`. Use the full fitted pair. The diagnostic recorded the original bounds diagonal times 0.01 as the assembly target. The historical overlay read `rim.target`. Do not add this system property to application code.
2. Before computing the cross field, split the following **seven existing edges at their midpoints** in this order. Recompute normals. These are zero-based input vertex IDs in the original fixture. Confirm the ordering and both endpoints before each split. Never apply these indices to an arbitrary mesh.
3. In `NDirectionField`, after the KCP13 solve, find faces with nonzero triangle index. At the existing singularity insertion loop, choose the incenter for both gloves, retaining the normal aligned-edge decision elsewhere. This changes the point passed to `splitFace`. It does not mark new edges, launch feature traces or constrain the entire glove to a feature.
4. Solve the ordinary seamless problem, check the projected map and pull the quantized skeleton. Measure all components before attempting the current embedding and surface extraction.

```text
# Equivalent to the original fixture harness, in order
for offset in [0, 129974]:
    for base in [17315, 19367, 19887]:
        u = base + offset
        splitEdge(edgeBetween(u, u + 8), midpoint(u, u + 8))
splitEdge(edgeBetween(149357, 149365), midpoint(149357, 149365))
computeNormals()

# Inside the field's existing split loop on the working copy
if triangleIndex[f] != 0:
    m = min(vertexIdsOfFace(f))
    glove = (101596 <= m < 129980) or (231570 <= m < 259954)
    useIncenter = glove or anyAlignedEdge(f)
    weights = [length(p1-p2), length(p2-p0), length(p0-p1)] if useIncenter else [1,1,1]
    point = sum(weights[i] * p[i] for i in 0..2) / sum(weights)
    splitFace(f, point)
```

The original expressions were `17184+131`, `19244+123` and `19756+131`. The seventh edge is additional. The ranges above test the minimum vertex ID of the face at insertion time, not every vertex independently. The application still uses the incenter only for triangles touching aligned edges. Its normal case is the barycenter. There is no application rule for the seven midpoint splits.

| Diagnostic result | Open | Grip |
|---|---:|---:|
| Seamless pass including preceding setup, seconds | 16.229 | 16.146 |
| Through quantization, approximate seconds | 19.33 | 19.16 |
| Final violated constraints / flipped triangles | 0 / 0 | 0 / 0 |
| Components with no motorcycle graph | 12 | 12 |
| Quads extracted separately on just those components | 15,328 | 15,328 |

The diagnostic folder is `tmp/rolls/ribbon/audit/pleats/long/sector/`. Check `shape/parts.log`, `shape/rope.log`, `mix/TraceCoverage.java`, `mix/NDirectionField.java`, `mix/coverage-gauntlets*.log`, `mix/EvenMesh.java` and `mix/CollectPeriodic.java`. The complete gauntlet run stopped at the skeleton in the successful control. The 15,328-quad images are partial, never a full assembly acceptance test.

### Why those interventions were tried

Isolating the first 90 parts identified 23, 31, 32 and 90. Gloves are components 90 and 180. Both open gloves failed in isolation, while the gripping 180 passed. Ordinary midpoint experiments near the certificate, normal tests and piercing checks did not solve the general case. Using an incenter on singular triangles rescued the isolated glove, but a blanket placement change alone still left failures on the complete pair. On ropes 23, 31 and 32, the baseline and control had two opposite-index singularities. Splitting the shared edge removed the pair and passed on all three. Splitting across it failed on 23 and 31 but worked on 32. The mixed experiment also tried joined and neighboring-face variants. The joined control was infeasible in round one and the neighboring version hit an ambiguous choice. The exact successful fixture procedure is recorded above.

**Next controlled experiment.** Run stock, glove placement alone, shared-edge splits alone and both on both poses. Record the original face and component of each certificate row, the index sum, rotations, UV flips, transition residual, quantization, periodic count and final grids. Identify candidate edges by adjacent opposite indices and geometric criteria, then recompute the field and accept only validated improvements. Test incenter versus barycenter by the resulting child triangle quality and solver feasibility. Validate ordinary meshes and crease cases too. A general rule and a complete gauntlet extraction remain open questions. Do not encode the component numbers or change the model to make the benchmark pass.

## 3. What the application now does

Read Java paths relative to `ixdar-app/src/main/java/ixdar/`. The work started with 13 existing proposed files. The following describes the complete proposal, including that inherited work.

| Stage | Current behavior and source landmarks |
|---|---|
| Input | Feed triangulated geometry directly. Joined parts retain separate connectivity inside one solve. A join does not Boolean-union them or give each piece a separate resolution. `QuadLayoutNode` no longer rejects every surface with an adverse corner-normal test. `SeamlessParameterization` checks actual triangle orientation. |
| Field | KCP13 in `geometry/mesh/data/fields/crossfield/NDirectionField.java`. Optional alignment and cone relocation live in `FeatureFieldAlignment`. Aligned singular triangles use opposite-edge-length weights. Synthetic feature starts are unnecessary for normal feature-free inputs. |
| UV and traces | `SeamlessDofSystem`, `SeamlessProjector`, `FeatureSeedPlacement`, `MotorcycleGraph`, `Trace` and `QuantizedMeshGrid` carry optional crease constraints, including cut edges, feature traces and quantization. A feature seed is a deliberate origin on a prescribed crease; it is distinct from a singularity. |
| Embedding | `geometry/mesh/quadlayout/embedding/LayoutEmbedding` copies the skeleton, places nodes and slices arcs. `OrderedCrossings`, `CrossingPort`, `StripCrossing`, `CollapsePriority` and `OrderedStripRouting` retire zero arcs before physical carving. Both the isolated node and the grouped graph use this path. No congestion toggle remains. The subsequent contraction, conformance and re-carve machinery still serves the remaining operators. |
| Periodic parts | `gridmap/PeriodicComponents`, `PeriodicChart` and `PeriodicGrid` handle closed, unseeded Euler-zero components. `ArcNetwork` and `ArcNetworkRecarve` carry source-face membership. Ordinary patch floods and quad extraction exclude these faces. `LayoutPatchMaps`, `GridMapQuadsNode`, `PatchSurfaceGeometry` and `QuadLayoutOverlay` include periodic output. `QuantizedMeshGridNode` handles an entirely periodic input. |
| Solver | The experimental Newton damping, spring edits, Boolean remeshing and gauntlet-specific refinement are absent from the application. Do not infer their performance from the current armor runs. |

### Original incident and earlier variants

The recorded GLB was `cromwell_movie/assets/charles/armour/ii140_breast/source.glb`, 15,174 vertices and 30,088 faces. The wedge study recorded SHA-256 `F101D1A17474F273421A062DC5ABD9ACB0332B3BE68E1F81A4F0EFFE5F31BF01`. Reproduce with alpha 15 degrees, target edge length 1, crease cosine 0.2 and all shells. This incident must remain distinct from today's procedural breastplate.

* As supplied, the earlier guard rejected faces 12379, 15671, 15673, 15677 and 19832. The diagnostic `repair_mesh(min_shell_faces=1)` control hit round zero, certificate 0.04510. The largest-shell control had 17,008 faces and 20 cones. It hit round one, certificate 0.04545. Omitting crease alignment on the largest shell yielded 174 patches. These are historical controls, never the acceptance input. The latest recorded as-is rerun with the entry veto removed reached round zero, certificate 0.01626, before embedding. See `tmp/rolls/production/final-incident.log`.
* The earlier crease study measured pinned, traced, embedded, layout and quad coverage independently. A changed the field, 1 pinned creases across cut edges, 2 introduced feature traces and protected feature arcs, h held those arcs in relaxation and 3 relocated cones onto crease corners. The archived A, A1, A12, A12h, A123h, F123h, G123h, ablations and whole-shell tables are in the appendix. Variant letters identify saved revisions. They are not runtime switches. The inherited full proposal was G123h. High pin coverage alone did not ensure edge coverage or feasibility.
* `tmp/incident/interventions.txt` distinguishes removing either pin from changing its axis. Removing either 20179 or 20277 opened the largest-shell case. Removing 31131, 10324 or both did not rescue the repaired full input. Turning alignment off did. The smaller wedge comparison on `626c8ed04` froze the field and changed a single axis. Only switching 20179 succeeded.
* At vertex 6857 two zero-index faces, 13385 and 17012, subtend 5.2603° and 11.7729°. After rescaling, rays at 196.5713° and 212.9508° both rounded to the 180° arm. Pinning both to constant U collapsed the wedge. Check signed quarter turns before imposing exact equalities. The field residual on each face separately did not reveal the conflict.
* Reconstructed `BommesCrossField` from `0fee706c0`, parent of `70a95436b`, with mesh and solver API adaptations. Both BZK09-style field trials and KCP13 could collapse the same wedge. Hard guidance with open sectors and incenter placement gave 113 patches on the largest plate, the original axis intervention 253, and curvature-guided Bommes with corrected sectors 612. Unguided Bommes got stuck at embedding vertex 8440. On the repaired full part, both corrected Bommes trials reached UV, with 201 or 140 cones. The repaired hard-field trial needed incenter placement and later exhausted 4 GB. A solver swap is insufficient. BZK09 §5.2 concerns direction constraints and does not establish the proposed cone relocation rule. Compare MPZ14 supplement §3 condition 4, BCE13 injectivity, LCK21a §§4.4 and 6 and the LCBK19 embedding definitions.

### Procedural controls and the rolls

The direct DSL comparison used master `60415dcd0` and a separate ticket overlay. Saved breast geometry first flagged polygon 6268 after solidification. It produced one flagged polygon, two flagged triangles via shorter-diagonal triangulation and five after fan export. Reload preserved the exported triangle multiset. Replaying the saved library with later fitting data differed by up to 1.88 mm. Live breast and gorget had zero flagged faces across all stages. Native mixed polygons failed in `NSmoothRefinement`. The triangulated plate alone gave 104 patches on master, 89 with the proposal and 73 on master without creases. Both full assemblies with creases failed in UV. Certificates localized to the breast side and front neck rolls. Without creases both passed UV and exhausted 4 GB in embedding.

Keep generated geometry unchanged. The related `ai-workspace/ixd/watertight.py` source check refused the reloaded GLB workaround and flagged a generated doublet. Scan and blockout controls passed. That tooling lives outside this branch. Use repair for appropriate scan inputs only. No dimension changes, removal of hardware, filtering components or Boolean substitution count as a procedural fix.

On isolated rolls the proposal improved UV. In the full assembly it could merge breast cones and repeatedly move gorget cones along a crease. Rejecting occupied targets rescued breast only. Rejecting moves starting on features rescued gorget only. Both guards together passed both UV and motorcycle tests, with zero nonpositive triangles, zero seam residual, 1,912 and 3,708 aligned sides and 11 targeted methods. Disabling all moves also passed these two but broke the cube. A junction-only variant passed quantization and then failed in memory or coverage. The combined guard in `tmp/rolls/candidate/` was a diagnostic variant. Compare it to source before assuming it shipped.

On that candidate the breast had degree-two subdivisions on patches 457/469 and 490/497. Balanced strip counts alone failed at node 742. Allowing degree-two extension starts propagated the subdivisions and gave 18,663 quads, 3,019 patches and zero off-grid nodes. For the gorget, three 96×8 swept beads had no origins. An isolated bead with no starts produced an empty graph, one start pinched it and two caused a winding error. Offsets 0, 4, 384, 388 gave four patches and 2,873 quads. Combining these fixture seeds with first-sector stopping produced 24,771 gorget quads and 7,298 patches. Neither intervention is the final periodic solution.

### Motorcycle stopping and storage

In the aligned gorget trial, trace 125 crossed 66,625 segments with 6,379 meetings. Its first qualifying hit was at distance 13.535 but it continued to 33,373.897. Changing alpha from 15° to 30° did not shorten it. Stopping non-feature traces on the first qualifying sector collision, before both directional conditions were satisfied, cut the longest trace to 213 segments. It produced 40 patches and 856 quads on an isolated breast side pair, but two five-corner flange cycles on the full breast, first invalid rectangle 391. This falsified the general shortcut. Do not claim that it preserves the intended rectangle guarantee.

The separate default, feature-free heap trial on master found 84.9% and 70.0% of passages on the breast and gorget rolls. They required 1,022,075 and 2,899,373 edge splits. The first-hit control reduced those to 17,611 and 55,246 but deliberately stopped after carving. The gorget failed minting lanes. On the breast, chord replacement kept 2,156,796 live faces while the face ID bound grew from 2,195,177 to 7,430,704 and the half-edge bound reached 16,084,012. Dense storage by historical ID was a separate pressure point, tracked under PATCH-132.

## 4. Union, triangle quality and Newton

### Boolean input and labels

The ordinary engine join keeps shells distinct. Boolean union changes surface topology and triangulation. Two-input UNION reduced the breast shell and ropes from nine shells to one and produced 26,120 quads and 4,941 patches. Joining hardware afterward gave 28,050 quads and 6,633 patches at 4 GB. The fitted gorget batch union flagged five faces, split 1/2/2 across front, rear and collar. Selective pre-fit union flagged 38. They stopped before field construction. Ignore early module-resolution, obsolete port and old rail runs.

The breast UNION dropped `breast_plate` and `breast_edge` tags. BATCH_UNION had 29,544 exact, 359 extra dual-tagged and 27 untraceable faces out of 29,930. On labeled cubes both names survived but all faces resolved to the second label. Vertex tags propagated by geometry nodes and per-face label membership answer different questions. Verify actual per-face source membership and generated-face semantics, not just the name list. See `tmp/rolls/labels/VerifyTags.java` and MESH-129. No union or label-system replacement was adopted here.

### Local geometry studies

The union increased sub-degree triangles from 11 to 858. Of 100 fused plate cones, 42 lay within 2 mm of a sub-degree edge. There were 3,277 elongated plate quads longer than 10 mm. Patch 1112 was 21×2 despite covering 4.09% of the area. The eight initial and fixed-budget trials compared original, strict, guarded same-operand diagonal flips and locked variants. Guarded flips reduced stretched quads from 28.46% to 1.88% at the default budget and from 31.67% to 15.05% at 150 iterations. Strict flips were worse. Unguarded edits folded two faces. The reduction trial broke seam preservation. The locked variant added 22 collapses and four flips. All retained variants still had a minimum angle near 0.00151°. Neither that minimum nor final patch count alone predicts quality.

A stretched quad here has longest edge more than five times shortest. A sharp or bad quad has a corner below 30°. At fixed 150 iterations, hardware included, face 5246 supplied 50 limiting steps. Two local flips cut its three-face neighborhood from 54 limits to three and stretched output from 31.67% to 27.44%. Both still hit the inversion cap at every step. CRAW-153's older November 25 scan experiments on ridge and chord initialization converged on both scans. Its later patch-unit re-carve completed six of eleven, with four routing failures and one node failure. Those historical trials were separate from these changes.

The local re-carve trial scored triangles by 4√3 times area divided by the sum of squared edge lengths. Below 0.02, try dissolution, slide, snap, a one-vertex reroute or a regular-node move. Require positive orientation, more than 5% improvement in local worst score, disjoint simultaneous neighborhoods and a validated partition. The three-pass hardware-locked run recorded 1,322 dissolves, 1,102 slides, three endpoint snaps, ten reroutes and 242 node moves. It removed 1,336 vertices. Reconstruction itself affected results. With connectivity and provenance fixed, three passes reduced stretched output to 28.22% and sharp output from 44.25% to 33.90%. The no-edit control matched byte-for-byte. Repeating before and after three-connectivity refinement, including spring relaxation, still hit the cap on all 150 iterations. Independent edits before refinement gave the best final angles. Springs before refinement gave the best median bound. No global path search was attempted here.

### What actually limits the step

Newton moves a piecewise linear grid map on the refined triangles. A positive Jacobian is needed on every triangle to keep the inverse map locally usable for extraction. Along a proposed direction, signed area is quadratic in step length. `GridMapOptimizer.maximumStep` bounds the shared step at the earliest impending collapse. These trials stepped at 0.8 of that bound before any further line search restriction. A tiny altitude and large relative motion can limit everyone. A tiny triangle translating rigidly need not limit anyone. This is different from imposing a maximum displacement equal to the smallest input edge. Patch boundaries and the refined triangulation determine which local maps must stay positive.

At 150 steps the original output moved only 0.189 mm at the median quad center, 5.82% of its own mean edge. 86.5% moved under 1 mm. The fixed comparison matched cells by patch and grid order. The strongest solver evidence came from **eight byte-identical starting grids** under `tmp/rolls/trial/solver/only/`. Disregard the earlier non-isolated trials that also changed interior solves.

* Original global diagonal ridge scaled with the largest diagonal. A relative factor of 1e-10 gave an initial 535.193. Using machine epsilon with the same 1e-12 floor yielded 0.001188. The global penalty can inhibit harmless translations.
* The area trial added a positive semidefinite Hessian term `min(0.01/D², 1e10/S) g gᵀ` before seam rotation. D is signed double UV area, g its six-coordinate gradient and S the squared lengths of the two outgoing edges summed. A separate local variant penalized the full relative displacement gradient. Energy, gradient, inversion checks and Armijo search stayed fixed.
* At the normal 60-second budget, baseline, reduced ridge and reduced ridge plus area damping took 54.44, 26.24 and 12.00 seconds, with 24.29%, 1.50% and 1.44% stretched. All had 28,050 quads and zero UV flips or rejected grids. At fixed 150 steps, the last variant moved 35.52 mm at the median versus 0.19 mm. The native scene replay took 156 iterations on a separate run. These changes were restored after the experiment. No claim of geometric fidelity follows from angle statistics alone.

## 5. From separate components to ordered crossings

### Joined, standalone and sequential controls

The temporary solver overlay ran the joined tassets twice, producing 31,320 and 31,072 quads on 244 patches. Their embeddings already differed before Newton. Back, gorget, vambraces, cuisses and sabatons exhausted 4 or 8 GB. Besagews, pauldrons, gauntlets and greaves hit the earlier fold veto. Isolated backplates, gorget plates, shoulder and toe cap passed. Elbow exhausted memory, thigh hit the event limit, shin and discs flagged folds and the cuff timed out. These are earlier results under `tmp/rolls/trial/armour/`.

A separate 8 GB trial processed connected components sequentially while keeping the assembly target. Tassets finished 16/16 with 30,848 quads and 244 patches. Back finished 154/164, with eight motorcycle limits and two dual simplex failures. Pauldrons finished 16/18. The gorget finished 117 and hit 50 event limits before part 168 exhausted memory. The temporary five-file change was restored. It did not establish correct label transfer. Per-component processing alone cannot cure a pathological component.

### Gorget 168, the smallest useful stress test

Use the fitted front `turned_rope` rim in `tmp/rolls/trial/armour/gorget/splittrial_gorget.dsl`. Parts are one-based in first-face order. It starts at face 23,880, has 1,552 triangles and uses assembly target 0.00490859. Do not rescale it as a standalone rim. See `tmp/rolls/rim168/{Rim.java,results.md,finish.log}`.

* 24 traces, 8,008 arcs, 6,464 zero arcs, 3,998 patches and 417,407 initial embedded vertices. The 12,131 chart segments became 423,762 passages after node insertion. Traces 5 and 10 alone accounted for 410,546. Their first positive/negative meeting records were 3/1,969 and 3/1,983.
* The original order minted 412,617 lane vertices. Collapse 3,929, arc 193, moved a fan of 49 beside a 65-vertex path. Its 48 logged zero-arc drags created 132,929 vertices. At that point 692,422 of 773,222 new vertices lay on live zero arcs, 6,848 on positive arcs and 73,952 off live paths. A vertex can still support a working triangle. These counts do not justify blind deletion.
* Five placement permutations gave 306,802–331,469 passages. At 3,500 collapses, smallest fan first reduced new vertices from 49,699 to 30,399, then reached 906,522 by 4,080. Favoring critical survivors gave 804,051 by 1,000 versus 2,572 in the control. Different stops preclude comparing terminal counts as fixed work.
* A selected placement permutation, seed 4, plus fan priority completed with 2,911,526 triangles before re-carve, only 1,930 afterward and 4,106 after refinement. Newton took 11 steps. The result had 812 quads, 14 patches, Euler 2 and no flips or rejections. This diagnostic established how much transient triangulation could disappear. It was not a deterministic general solution.

### Prototype sequence and equivalence checks

The user rejected an ordering workaround and asked to preserve a triangle route through congestion. The prototype under `tmp/rolls/ribbon/` stored crossing **order**, since two arcs can traverse the same sequence of faces in different lanes. The current version represents each triangle and vertex neighborhood as a disk. Adjacent ports see reversed lane order. On retirement of a zero arc, splice the departing node's fan into the channel in cyclic order. Preserve critical nodes and feature motion restrictions, retire positive bigons and loops as permitted, then materialize surviving strips. Check paired crossings, noninterleaving turns, path continuity, simple paths, claims, cyclic incidence, balanced opposite sides, Euler and region coverage. Retain the physical re-carve of surviving paths.

1. `Ribbon`, `Sequence`, `Stable`, `Physical`, `Full`, `Compare`, `Independent`-mode and `Ordered` artifacts document successive controls. In the comparison run, 335 sphere operations matched through chained monogons up to the first non-simple split, patch 17. The early prototype still used a fallback there. Independent rim 168, back 3, back 86 and sphere finished at 4 GB. Rim 168 carved 20,682 faces then re-carved 2,058, giving 884 quads on the same 14 patches. Six strips were sized at 146 instead of 134. Matching connectivity does not imply equal sampling density.
2. Of 13 figure files, 12 completed. Rockerarm was duplicated, making 11 of 12 distinct successes. Sphere Random stopped on 114 flagged faces before layout. Completing runs matched Euler with zero flips, rejected grids and port fallbacks. The paired trial saved 48 native views. `Queued` replaced full scans and the 20k diagnostic limit. T. rex, 699,764 faces, still needed `Compact` to release temporary state before Newton after an 8 GB failure.
3. Physical and compact T. rex gave 33,654 and 33,891 quads, 31,647 patches and 1,014 matching irregular vertices. Under-30° corners affected 15.962% versus 22.145%. This was a real quality warning. Reducing transient faces can still increase the mesh passed to Newton.
4. `TraceReplay` missed point-loop retirement. `ExactReplay` locked only the first round. `LockedReplay` also fixed patch side order and replayed the remaining collapse and split decisions. Rockerarm, Botijo, Feline, Buddha and T. rex matched post-contraction node IDs and positions. T. rex matched 16,391/16,391 before extension and only 21,909/31,605 after. First materialized paths were 43.9% longer. Refinement went from 1,667,828 to 1,970,836 triangles. Equivalent endpoints do not fix routes, extension decisions or grid sizes.
5. `FanReplay` took shorter legal detours around free vertices. `RouteReplay` and `Routed` added a per-arc dynamic program. Candidates are either endpoint or an interior edge crossing; only outer lanes can claim their adjacent free vertex. Cost uses estimated 3D length plus 0.23 times edge length for a minted lane. This is a heuristic, sensitive to arc order. Locked T. rex length went from 658.261 to 472.680 versus 457.477 physical. Independent routed refinement fell to 1,628,826 and bad angles to 17.005%, with p95 edge ratio still 20.47. Gorget 168 refined faces fell from 5,234 to 3,368. See the appendix for the 12 fixtures and three isolated armor parts.
6. T. rex initial, six-step and 32-step trials gave 17.026%, 17.005% and 16.399% bad quads. The original six-step stop was consistent with the 60-second budget. Regular median displacement was only 0.01194% of local edge at six and 0.26273% at 32. The 65% minimum lane-spacing experiment changed counts and gave 16.772% at six. This did not identify a robust spacing rule.
7. The later **pairwise ridge** experiment differs from the union breast's area damping. Replace the global diagonal maximum by the maximum of each adjacent U/V pair and add the same ridge to both, with the same floor. At 32 steps T. rex dropped from 5,514 to 840 bad quads and median motion rose from 0.263% to 69.28%. A clean replay matched the first 32 log lines. The extended run reached 111 steps and 579 bad quads. All 15 cases retained irregular positions with zero flips/rejections. Rockerarm gained one bad quad. Use `trex-caps.log` for limits; the block diagnostic counted skipped roots as zero. The extended budget is a separate run, not the fixed-work comparison.
8. Same-JVM timing medians for six T. rex steps were 18.565 s global and 5.266 s local. The 111-step local solve took 51.151 s. Fourteen smaller medians summed to 6.158 versus 5.603 s. Some individual cases slowed down. The appendix preserves repeated trials. No Newton variant was integrated.

## 6. Fold checks, coverage and periodic extraction

The joined audit repeated breast and tassets with byte-matched outputs. Five other meshes had **34 missing regular components** according to `ArcCensus`, which supersedes the earlier coverage probe. Back had 2, cuisses 2, gorget 6, sabatons 4 and vambraces 20. Remove the scratch four-million guard only when interpreting those diagnostics. There were also five initially refused inputs. The 38 disposable geometry probes localized folds in plate/rim, rolls, rivet, hem and lining operations. For example the 61.5 to 45.0 and 0.00085 to 0.00035 trial removed flags on its fixture. Geometry-changing controls tested input only. Never use those dimensions to bypass the bug. `Piercing.java` tested strict same-component edge/interior crossings, without coplanar and contact coverage.

The input refusal came from PATCH-127, commit `9f525e312`. Surface normals folding relative to their neighborhood do not by themselves prove the computed UV map will invert. With that veto bypassed, pauldrons and greaves produced 12,012 and 32,185 quads; besagew reached an uncovered component; the glove cases failed the solver. Sphere Random passed BCE13 then hit the motorcycle event backstop. A scratch increase from 8 to 512 events per face permitted 8,008 events against the former 7,008 cap. Ordered and physical trials gave 382,177 quads in 5.64 s versus 350,666 in 6.02 s. Area 75.87954 and target 0.0172461 suggest about 255,119. Investigate event progress and density separately. This was no approval to remove the limit or include Sphere Random in normal sweeps.

A torus has Euler characteristic zero. Its signed field indices can sum to zero with no singularities or with cancelling pairs. Rockerarm has 18 singularities and traces normally. The missing parts had none. The torus is a quotient of a developed plane by two periods when the map admits such a development. A general seamless map can rotate on transport; a pair of arbitrary U/V cuts is insufficient. Validate periods before sampling.

* Besagew rings 3 and 15 plus components 21–23, 30–32 and those indices plus 90 on each gauntlet produced 26 unseeded tori. Across 15,528 cycles the experiment saw no residual rotation, two independent translations and determinant magnitude equal to UV area. The 18 ropes had reduced short periods 0.869–0.954, which would round to a single repeated cell. Eight cuffs measured 4.066–4.414.
* The 9.51/19.46/19.06 s besagew/open/grip measurements included upstream work. Component classification alone was 9.44/61.34/63.63 **ms**, and period finding 10.84/44.00/43.33 ms. `PeriodCheck`, `StageTimes`, `PeriodMesh` and `EvenMesh` distinguish these stages.
* The chart develops faces by a dual tree and finds generators from remaining edges outside a primal tree. Reduce the lattice, orient it, check positive face areas, rotational consistency, degree-one area and integer cycle coordinates. Sample the parallelogram with wrapped row/column indexing and no duplicate seam endpoints. The shorter axis has at least four columns. Rows follow the period length ratio. This is an implementation decision for usable circumference, not a theorem about optimal resolution.
* All 26 prototype grids closed. Dense 8×70 besagew had one normal mismatch. The selected two 4×35 rings added 280 to 5,622 quads extracted separately in 26.49 s, giving 5,902 across 24 components. Both partial gauntlet images have 15,328 quads across 12 components each. One cuff and trim gave 4,048. OBJ reload triangulated the grids, so use the native scene capture for visual assessment. `PeriodicLayoutTest` checks a 32×12 input torus alone and beside a traced sphere, with closed edges, Euler, valence and surface counts.

## 7. Integration sequence and final results

1. Periodic-only integration still had physical-first embedding. Besagew produced 17,214 quads in 56.51 s with 280 periodic. Breast and back ran out of 8 GB after about 54.04 and 40.81 s, respectively, during endpoint dragging and chord insertion. The older scratch successes used a different embedding.
2. A temporary congestion gate enabled ordered contraction when zero-arc crossings exceeded constraint edges on eligible closed meshes. Breast, back and gorget passed at 4 GB, in 14.478, 45.038 and 86.288 s. Their ordered stages reduced 80,758, 180,294 and 283,998 arcs to 4,401, 9,815 and 23,464. They saw 550,123, 2,319,129 and 1,601,908 crossings on zero arcs. Breast intermediate faces fell from 2,156,812 to 171,102. The earlier 8 GB breast and back runs took 14.39 and 43.58 s.
3. The final user decision was **one algorithm**. The congestion threshold, feature exclusion, early-contraction socket and physical-first assembly were removed. Feature arcs are flagged, curve nodes cannot move via ordinary arcs, and bigon handling prefers keeping a feature. The standalone embedding output now has zero arcs retired. Tests check surviving arc ownership, critical placement and region coverage, rather than expecting all 245 sphere patches to survive as 245 embedded patches. The sphere control had 47 at that stage. Conformance and grid extraction follow.

### Complete armor assemblies, final single-path run

The desktop runner `tmp/rolls/unified/ArmorGrid.java` evaluated each staged DSL, pulled `tri.geometry`, computed normals, bound the resulting mesh to `QuadLayoutNode.overSceneModel()`, then pulled `layout.geometry`, `layout.surfaces` and the T-mesh. No repair, union, feature override or component filtering was added. Total seconds start before DSL evaluation and end before writing replay data. The failures report JVM-inclusive wall time. Some runs overlapped. These numbers are observations, not a controlled speed comparison.

| Assembly | Heap GB | Embed s | Total s | Quads | Outcome |
|---|---:|---:|---:|---:|---|
| Breast | 4 | 7.11 | 14.923 | 19,111 | Pass |
| Back | 4 | 32.75 | 51.216 | 23,222 | Pass |
| Gorget | 8 | 56.85 | 83.131 | 30,291 | Pass |
| Pauldrons | 4 | 1.56 | 15.878 | 12,012 | Pass |
| Besagew pair | 4 | 4.59 | 80.181 | 5,902 | Pass |
| Vambraces | 4 | 27.95 | 40.365 | 18,922 | Pass |
| Tassets | 4 | 1.18 | 8.599 | 23,024 | Pass |
| Cuisses | 8 | 101.70 | 136.107 | 51,290 | Pass |
| Greaves | 4 | 13.42 | 37.263 | 32,185 | Pass |
| Sabatons | 8 | 68.87 | 86.630 | 26,256 | Pass |
| Gauntlets open | 8 | — | 15.33 | — | UV infeasible |
| Gauntlets grip | 8 | — | 25.20 | — | UV infeasible |

The ten completed cases all reported zero rejected patch grids. That says nothing by itself about angle quality, overlaps, source distance or labels. Do not use the earlier cuffs-only screenshots for the failed full poses.

### Reference runs

The Mac scene sweeps used the 11 distinct reference models in both modes. Each cell in the last two columns lists quads / patches / seconds. The earlier column is the default physical-first control immediately before removing the gate. A star marks a separate local completion after a 10-second Mac timeout. Mac wall times were 97 s default and 113 s with creases, including restarts. The unmodified graph loads the OFF and calls `quad_layout(geometry=model.geometry)`. The other adds `feature_dihedral_cos=0.2`.

| Mesh | Previous default quads | Unified default | Unified creases |
|---|---:|---:|---:|
| Block | 21,882 | 21,129 / 151 / 4.4 | 21,129 / 151 / 4.0 |
| Bolt | 12,422 | 13,142 / 42 / 2.0 | 11,348 / 70 / 1.6 |
| Botijo | 12,132 | 11,874 / 718 / 4.5 | 8,621 / 1,037 / 7.089⋆ |
| Buddha | 20,304 | 20,484 / 2,276 / 15.657⋆ | 20,484 / 2,276 / 15.704⋆ |
| Elk | 12,789 | 12,629 / 446 / 3.5 | 12,920 / 934 / 4.2 |
| Fandisk | 15,163 | 15,163 / 338 / 2.2 | 12,368 / 368 / 2.2 |
| Feline | 9,872 | 9,794 / 1,605 / 5.4 | 11,458 / 2,253 / 6.173⋆ |
| Fertility | 13,056 | 11,081 / 254 / 3.5 | 11,081 / 254 / 3.7 |
| Hand | 12,191 | 12,049 / 469 / 1.9 | 14,500 / 829 / 2.5 |
| Rockerarm | 12,629 | 12,623 / 87 / 3.5 | 12,790 / 95 / 4.0 |
| Sphere base | 17,051 | 15,104 / 59 / 1.3 | 15,104 / 59 / 1.3 |

Earlier same-machine controls separated variation from the subsequent algorithm change. Physical and gated Feline both gave 9,872 / 1,605 at 6.476 and 5.637 s, despite an earlier Mac result of 9,844. Pre-periodic and periodic-only crease Botijo both gave 15,843 / 1,037 at 6.619 and 6.055 s, compared with 15,821 on the Mac. The final change to **8,621** on local Botijo is much larger. Its objective and zero-arc count were unchanged at 6,101.797 and 4,316 of 7,582. It still produced 1,037 patches. Besagew likewise dropped from 17,214 to 5,902. Compare pre-extension endpoints, geometric strip lengths, post-extension topology, integer strip dimensions and area-weighted edge distributions before blaming Newton. Freeze strip sizes in a controlled replay. Recheck feature-curve fidelity, small corners, p95 aspect and distance to source. No quality equivalence has been demonstrated.

### Viewing, rerunning and checking the transfer

Use the Ixdar quad-layout scene for visuals. The initial remote breast capture via `formed.off` demonstrated the 28,050-quad result but omitted the actual DSL dependency path. The direct union DSL later reproduced it by explicitly staging `armour_breast.dsl`, `armour_plate.dsl`, `fit_round.dsl` and the body GLB. See `tmp/rolls/union/capture-dsl.ps1`. The host did not automatically discover all imports. An OBJ viewer triangulates quads. External diagnostic plots in older scratch directories are not engine captures.

For the final ten native pictures, open `tmp/rolls/unified/index.html` after copying the data. The temporary `QuadLayoutScene.java` loader in that folder replayed saved patch surfaces in the real engine. The scene was stopped and the ordinary class rebuilt afterward. The stock scene cannot be assumed to load the scratch format. To reconstruct it, use big-endian 32-bit fields. Write vertex and face counts, XYZ floats per vertex, four integer indices and one integer patch ID per quad, then patch count and a length-prefixed neighbor list per patch. Include empty rows for isolated periodic patches. Rebuild mesh normals, attach the patch ID field to the geometry bundle and call the existing overlay's `setLayoutPatchSurfaces`. Frame the fitted mesh. Save captures with the CLI. Do not ship a temporary replay class in the application.

From the ticket checkout with the sibling assets and normal toolchain configured, reproduce the focused suite as follows.

```text
mvn test "-Dtest=PeriodicLayoutTest,PatchRegionsTest,TwoShellSeamlessTest,QuadLayoutNodeChainTest,FoldedInputRefusalTest,FeatureFieldAlignmentTest,FeatureTracingTest,QuadLayoutExportTest,EmbeddedTMeshPipelineTest,ArcNetworkRecarveTest,Carve*Test,Recarve*Test,Zero*Test,EmbeddedTMeshTest"
```

The initial periodic subset had 12 tests. A separate mixed test briefly brought this to 13 before consolidation. The expanded suite initially caught the obsolete 245-patch assertion. After correcting it and exercising feature flags on the cube, 54 passed, zero failed or skipped. `git diff --check` was clean. These were focused checks. The full ticket gate did not pass. Review the remaining helper-count and reuse warnings in the ordered code.

For scene comparisons use `ixdar-cli model-sweep` with the staged OFF glob, graph template, 10-second timeout and a fresh output directory. Preserve the two `tmp/suite-*.dsl` templates. Place each corresponding OFF beside its generated DSL on the host. A failed alias-based staging attempt and a scene restart missing `ixdar/platform/Clock` during rebuilding were infrastructure failures. Finish compilation before launching a sweep. The most recent `tmp/rolls/production/{default,creases}/sweep.md` reports supersede earlier files at those paths. Check `unified-*.log` for timeouts. The T. rex and Sphere Random experiments above used separate harnesses.

### Work left open

1. Generalize the two gauntlet interventions, rerun both complete pairs through the unified algorithm and capture full results in Ixdar.
2. Verify density and surface quality on crease Botijo, besagews, Hand, Sphere Base and T. rex. Retain Rockerarm as a seeded genus-one control. Keep the default feature-free path free of invented seeds.
3. Reproduce the original unmodified GLB. Do not substitute a repaired or largest-shell F5 launch. The ticket verification command `ixd wt done PATCH-129` stopped at the missing successful incident check. Preserve the actual failure until there is a valid capture.
4. Revisit the pairwise Newton experiment separately from topology changes. Check local quality as well as elapsed time and report limits on what the comparison establishes.
5. Verify the sibling work and ignored evidence survived the move. Keep the no-DSL-workaround and in-engine-only visualization requirements with the handover.
