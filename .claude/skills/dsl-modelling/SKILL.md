---
name: dsl-modelling
description: >
  Model geometry in Ixdar's DSL: the method, the statement grammar and every node's name, with
  `ixdar-cli nodes` for a node's ports, defaults and examples. Generated from the code by
  `ixdar-cli gen-docs`, so it matches the build. Use when writing, reading or debugging a .dsl
  file, choosing a node, or planning how an object is built in Ixdar.
---

# Modelling in the Ixdar DSL

The grammar and node sections below are generated from the code (`DslStatementForms`,
the `@MeshNodeAnnotation` registry). When one is wrong, fix the code and run
`uv run ixdar-cli gen-docs`; never edit between the markers.

<!-- BEGIN-GENERATED: dsl-lookup -->
Look up DSL nodes in the catalog the build writes: categories, a category's signatures, one node, or the nodes that do what a sentence says.

- `ixdar-cli nodes <query>` — Empty for the categories; a category (any case or spacing) for its signatures; a node id for its ports and examples.
- `ixdar-cli nodes --search <words>` — Words that must all appear in a node's catalog entry; lists the matching signatures.
- `ixdar-cli nodes --like <words>` — What is needed, in a plain sentence; lists the nodes whose docs say most of it, best first, with a score. Search this way before writing a node.

List inputs (square brackets, including inline comprehensions):
- `join_geometry.items` takes `GEOMETRY_BUNDLE[]` instead of `a, b`.

Profile example ports. A missing default does not imply a required input.

| Node | Inputs and defaults | Outputs |
| --- | --- | --- |
| `float_curve` | `points: STRING="0,0,1,1", values: STRING=""` | `closure: CLOSURE` |
| `merge_curves` | `a: GEOMETRY_BUNDLE, b: GEOMETRY_BUNDLE, c: GEOMETRY_BUNDLE, d: GEOMETRY_BUNDLE, e: GEOMETRY_BUNDLE, f: GEOMETRY_BUNDLE, g: GEOMETRY_BUNDLE, h: GEOMETRY_BUNDLE` | `curve: GEOMETRY_BUNDLE` |
| `profile_span` | `mode: STRING="section", gaps: STRING="", turn: INT=0, shape: CLOSURE, rise: CLOSURE, aspect: CLOSURE, gain: FLOAT=1.0` | `geometry: GEOMETRY_BUNDLE` |
| `profile_network` | `sections: GEOMETRY_BUNDLE, landmarks: STRING="", rows: STRING="", silhouette: GEOMETRY_BUNDLE, inserts: STRING="", profiles: GEOMETRY_BUNDLE, mirror: BOOLEAN=false, creases: STRING="", boundaries: GEOMETRY_BUNDLE, sweeps: CLOSURE, upper_weight: CLOSURE, paired_lift: CLOSURE, replace: STRING="", junctions: STRING="", patches: STRING="", branch_links: STRING=""` | `network: PROFILE_NETWORK` |
| `profile_loft` | `network: PROFILE_NETWORK, samples: INT=6, labels: STRING=""` | `geometry: GEOMETRY_BUNDLE` |
<!-- END-GENERATED: dsl-lookup -->

Read a bundled example before using an unfamiliar node. Search by purpose before deciding
a node is missing.

## Method

1. **Plan before writing.** Break the object into parts and write the plan down first: each
   part, the node chain that makes it, the nodes that are missing (each with the composition of
   existing nodes you ran and where it failed; see the create-node skill), the reference you work from
   and the views you will check it in. A project may fix the plan's form (Cromwell's Nightmare:
   `$REPO_HOME/cromwell_movie/PARTS.md`). A repeated part is a `def ... end` group called once
   per placement, never a copied block of statements.
2. **Everything is made in Ixdar.** Do not import meshes built elsewhere to stand in for a part
   the DSL should make.
3. **One part at a time.** Build a part, run it headless, look at it, then build the next. A
   file with many unseen parts hides which one is wrong.
   **Hot reload during iteration.** Start the mesh viewer once with `ixdar-cli run-scene
   --scene mesh-viewer --keep-alive`. Load the file with `ixdar-cli --pid PID model --path FILE`.
   Edit the DSL, its imported libraries or referenced GLSL and use `ixdar-cli --pid PID screenshot`
   or `ixdar-cli --pid PID multiview`. The next capture checks dependencies and reloads changes.
   Java engine edits require a rebuild and relaunch. Stop your viewer with `ixdar-cli stop-scene PID`.
4. **Look from known views.** Check each part with `ixdar-cli multiview` (front, side, top) and
   compare against the reference from the same orthographic views, with the reference overlaid
   where the scene supports it. Judge proportions from the orthographic views, not a perspective
   screenshot.
5. **A broken or missing node is a ticket, not a note.** When a node gives wrong geometry,
   refuses input its docs accept, or does not exist (after `nodes --like` with two or three
   wordings of the need found nothing close), do not work around it and do not write
   the problem into a DSL comment, a plan or this skill. Check the open tickets for it, file
   one when none exists (`uv run python generate_board.py create ...` in
   `$REPO_HOME/ixdar-tickets`, with the smallest DSL that shows it and a screenshot), and name
   the ticket in your report.
6. **Keep scaffolding out.** Debug statements, `breakpoint` lines and probe groups come out
   before the work is handed back.
7. **Only finished work goes to the user.** The user, 2026-12-12: "stop showing me things that
   aren't done". A part is finished when the side-by-side with its reference, from the same
   views, reads as the reference at a glance, and every note on the ticket holds. A list of
   ways it "still differs from the reference" means it is not finished: keep working. `ixd wt
   done` passing is not the test; it checks files and meshes, not likeness. A coordinator
   relaying the work applies the same test before showing anything, and sends unfinished work
   back to the agent instead of to the user. When the part cannot be finished, report the
   blocker with its evidence (the composition that failed, a capture of why), never a render
   for the user to judge.

## Idioms

- **Fields name their geometry**: `input_position`, `input_normal`, `input_tangent`,
  `input_vertex_index`, `input_face_index`, `input_mesh_edge_vertices`,
  `input_shortest_edge_paths` and `edge_paths_to_selection` need `geometry=`, the mesh or curve
  whose points the values are over, normally the one the field is applied to
  (`pos = input_position(geometry=grid.mesh)` before `set_position(geometry=grid.mesh, ...)`).
  Without it the run fails; nothing is guessed from earlier statements.
- **Thin organic shapes** (leaves, petals, feathers): a flat sheet, bent by a `set_position`
  field, then `solidify_mesh` for thickness.
- **Continuous surfaces** (arches, gables, gloves and trim): draw the outline with
  `curve_bezier` or `curve_through_points`, close it with `join_curves`, then use
  `fill_curve` and `solidify_mesh`. Sweep a profile for bent stock. Avoid chains of
  rotated cubes, hand-fitted coordinates and primitive boolean assemblies for smooth forms.
  Check connected components against the intended parts, then check contact and clearance
  across neighbouring parts. Closed shells can still float, overlap or leave visible gaps.
- **Repeats along a curve** (beads, crockets, a cornice): `resample_curve` for the points,
  `align_rotation_to_vector` on the tangent for each point's rotation (it turns +Y onto the
  vector, so model the repeated part along +Y), then `instance_on_points`.
- **One `def` group per repeated ornament**, imported from a shared module (`from lib import *`)
  when more than one file uses it.
- **One export per part**: each part goes out through its own `export_mesh` with its labels
  (`label_region`, `label_geometry`), so the parts stay separate downstream.

## Running

<!-- BEGIN-GENERATED: dsl-running -->
- `ixdar-cli run-scene --help` — Build, launch, profile, wait for, optionally screenshot, then shut down a scene.
- `ixdar-cli mesh-dsl-validate --dsl <file>` — Validate DSL text or a file against the node registry. A valid nonempty graph runs for a mesh probe. Check meshProbe separately from valid.
- `ixdar-cli multiview` — Capture 8 orbit viewpoints, each framed on a selection (the whole mesh by default), and composite them into a 4x2 grid PNG.
<!-- END-GENERATED: dsl-running -->

## Grammar

<!-- BEGIN-GENERATED: dsl-grammar -->
| Form | Syntax | Meaning | Unlike Python |
| --- | --- | --- | --- |
| comment | `# text to the end of the line` | Ignored. | As in Python. |
| geometry list | `join_geometry(items=[left.mesh, right.mesh])` | Join geometry in list order. An empty list produces empty geometry and a single bundle passes through. A positive merge_distance welds the combined mesh once. | A list input takes ordered values of its declared element type. For join_geometry use items instead of a and b. |
| geometry comprehension | `join_geometry(items=[expr for i in range(count)])` | Evaluate a geometry reference or inline call for each index starting at zero. Counts must be constant nonnegative integers. A source file can expand up to 4096 iterations in total. | Prefer comprehensions for regular rows and inline single-use calls in items lists. Keep distinct placements named when other nodes reference them. Only range(count) is supported. The index is local and must be a fresh name. |
| assignment | `id = node_type(port=value, ...)` | Runs a registered node or a group and names the result; later statements read its outputs as id.port. | Every argument is a keyword (port=value). A top-level node call requires an assignment. Calls may span lines. Values and arithmetic can also be bound to names. |
| number | `12 \| 0.5 \| -3.25 \| 1e-3 \| 2.5E+4` | A number: an optional -, digits, at most one . and an optional exponent; every number is read as a float. | No underscores, hex, complex or integer type; 1.2.3 is refused. Arithmetic on numbers is the arithmetic form. |
| arithmetic | `a + b \| a - b \| a * b \| a / b \| -a \| ( a + b ) * c` | Infix arithmetic wherever a value may stand: a port argument, a vector component, a return output, a def default if constant. Precedence and grouping are Python's: * and / bind tighter than + and -, operators of one level run left to right, unary minus binds tightest, parentheses group. Operands are numbers, vectors, port references, inline calls, group parameters and the nodes of the enclosing def. Two constants fold when the file is parsed; anything else becomes a hidden float_math (float and float field operands) or vector_math (vector + vector, vector - vector, vector * number and number * vector as SCALE, vector / number as SCALE by the reciprocal), named __inline_N like an inline call, so the graph view shows it. Nothing new runs at evaluation. The minus rule: a - after a value (a number, a name, a closing ) or >) is subtraction, so a - 1, a-1 and a -1 all subtract; a - with no value before it, such as x=-1, <-1, 0, 0>, f(a, -1) or (-1, followed by a digit is part of the number, and followed by anything else (-a, -(1), - 1) is unary minus. -3.5 and 1e-3 are single numbers. Refused with line and column: vector + number, vector * vector (use vector_math with DOT, CROSS or MULTIPLY), number / vector, division by a constant zero, a string, boolean or bare enum name or a non-numeric port (a mesh) as an operand, and a vector as a vector component. A group output has a type the parser cannot see: it counts as a float, or as a vector beside a vector in + and -. A bare node name works only inside a def (it means name.result); at the top level write name.result. | Python's precedence and grouping. No **, //, % or comparison, no operator on strings, and a vector times a vector is refused instead of choosing dot or component-wise. |
| string | `"text" with \n \t \" escapes` | A string; "true" and "false" read as booleans. | Double quotes only; 'single' quotes and f-strings do not exist. |
| boolean | `true \| false (any case)` | A boolean. | Case-insensitive: True, true and TRUE all work. |
| vector | `<x, y, z>` | A 3-vector; components that are references or calls become a combine_xyz node. | Use angle brackets with exactly three components for vectors. |
| bare name | `NAME` | A word that is not a reference or call, passed as a string: mode and enum values. | Not a variable lookup: an unbound name is a string, not an error. |
| port reference | `id.port` | The named output of an earlier statement. | As in Python. |
| inline call | `node_type(port=value, ...)[.port]` | An inline call creates a hidden node. Without .port it selects result. Use the actual output when different, such as float_curve(...).closure or merge_curves(...).curve. | Nested calls work inside arguments. |
| breakpoint | `breakpoint \| breakpoint("label")` | Stops a stepped run here; changes no normal run. | Not Python's debugger: it only stops the graph stepper. |
| group definition | `def name(param: TYPE = default, ...) -> TYPE: ... end` | Defines a group callable like a node; return(out=id.port, ...) names its outputs, once, anywhere in the body. | Closed by end, not by indentation; parameters must be typed; defaults must be literals; no nested def, no import inside a def. Use list comprehensions for repetition instead of statement loops. |
| import module | `import lib.masonry` | Binds the groups of lib/masonry.dsl under the qualified name lib.masonry.<group>. | As in Python. |
| import module as | `import lib.masonry as stone` | Binds the groups of lib/masonry.dsl under stone.<group>. | As in Python. |
| from import names | `from lib.masonry import group_a, group_b` | Binds just those groups of lib/masonry.dsl, unqualified. | As in Python. |
| from import all | `from lib.masonry import *` | Binds every group of lib/masonry.dsl, unqualified. | As in Python. |
| from package import all | `from lib import *` | When lib is a folder with no lib.dsl, binds every group of every .dsl module in it, unqualified. | Python would need an __init__ listing the modules; here the folder itself is the package. |
| import rules | `module = dotted path from the importing file's folder, optionally led by dots` | Imports bring in def groups only, never a module's statements, and read each module once. A cycle, a missing module, an unknown name, one name bound to two groups, or an import inside a def is refused naming the files. | Extra leading dots do not climb folders. Groups the root file star-imports are also callable by bare name inside the modules it imports. import lib on a folder, from . import x and from lib import submodule are not supported. |
| qualified call | `alias.group(port=value, ...)` | Calls a group imported with import, as a statement or inline wherever a call may stand. | As in Python. |
| unknown characters | `% ' ; { }` | Examples of symbols rejected outside strings and comments. The lexer reports the line, column and hint. | Use the DSL operator set. |
| bare node call | `node_type(...)` | A top-level node call must name its result. Assign it even for side effects. | A bare call is rejected. |

Independent examples. Imports assume the bundled DSL directory.

```dsl
# comment
# the north front
# geometry list
left = cube()
right = cube()
both = join_geometry(items=[left.mesh, right.mesh])
# geometry comprehension
row = join_geometry(items=[cube(size=i + 1).mesh for i in range(4)])
# assignment
base = cube(
    size=<1, 1, 1>
)
# number argument inside a call: radius=0.25
# arithmetic
s = float_math(a=2.0, b=3.0)
r = float_math(a=s.result * 2 - 1, b=s.result / 2)
v = <1, 0, 0> * 2 + <0, 1, 0>
# string argument inside a call: operation="MULTIPLY"
# boolean argument inside a call: flat_back=true
# vector argument inside a call: translation=<0.0, 2.4, 0.0>
# bare name argument inside a call: mode=SUBDIVIDE
# port reference
outline = cube()
item = transform_geometry(geometry=outline.mesh)
# inline call
r = float_math(a=float_math(a=1, b=2), b=3)
span = profile_span(shape=float_curve(values="1 0 1").closure, gaps="1 1", turn=1)
rows = merge_curves(a=merge_curves(a=span.geometry, b=span.geometry).curve, b=span.geometry)
# breakpoint
breakpoint("before cut")
# group definition
def twice(x: FLOAT) -> FLOAT:
    r = float_math(operation="MULTIPLY", a=x, b=2.0)
    return(out=r.result)
end
# import module
import lib.masonry
r = lib.masonry.floor_of(value=2.5)
# import module as
import lib.masonry as stone
r = stone.floor_of(value=2.5)
# from import names
from lib.masonry import floor_of
r = floor_of(value=2.5)
# from import all
from lib.masonry import *
r = floor_of(value=2.5)
# from package import all
from lib import *
r = floor_of(value=2.5)
# import rules
from .lib.masonry import *
# qualified call
import lib.masonry as stone
x = float_math(a=stone.floor_of(value=2.5).out, b=1.0)
# Rejected: Line 1, column 7: unknown character '%'
# x = a % b
# Rejected: Line 1: Expected '=' after variable ID. Found '('
# export_mesh(
#     geometry=part.geometry
# )
```
<!-- END-GENERATED: dsl-grammar -->

## Nodes

<!-- BEGIN-GENERATED: dsl-nodes -->
- **Closure** (1): evaluate_closure
- **Control Flow** (4): breakpoint, switch_float, switch_geometry, switch_vector
- **Curve Operations** (30): bi_rail_loft, circle_curve, clump_curves, collide_curves, curve_bezier, curve_boolean, curve_deform, curve_through_points, curve_to_mesh, curves_to_cells, fill_curve, fit_references, float_curve, function_curve, join_curves, merge_curves, mesh_to_curve, offset_curve, place_in_cell, profile_anchor, profile_loft, profile_network, profile_span, reference_strokes, resample_curve, root_curves, shading_edges, svg_to_curves, trace_outline, tube_to_curves
- **Dungeon** (5): astar_corridors, delaunay_graph, dungeon_grid_to_mesh, minimum_spanning_tree, random_rooms
- **Field & Data** (23): bound_box, capture_attribute, checker_material, export_mesh, field_at_index, input_face_index, input_label, input_mesh_edge_vertices, input_normal, input_position, input_shortest_edge_paths, input_tangent, input_vertex_index, label_geometry, label_region, load_mesh, load_picture, raycast, scene_model, set_material, skeleton, surface_creases, surface_metric
- **Geometry Operations** (6): convex_hull, delete_geometry, join_geometry, mesh_boolean, separate_geometry, volume_to_mesh
- **Math & Logic** (15): boolean_math, combine_xyz, compare, float_math, float_to_int, input_boolean, input_float, input_int, input_vector, integer_math, map_range, noise_field, random_value, separate_xyz, vector_math
- **Modifiers** (33): adaptive_bridge_loops, apply_bone, apply_shape_delta, attach_to_surface, bevel, bridge_edge_loops, cloth_drape, deform_along_curve, deform_handles, extrude_mesh, inset_faces, instance_on_points, keep_largest_part, loop_cut, mark_edges, merge_by_distance, mirror_geometry, mix_shape_deltas, realize_instances, repair_mesh, sample_surface_anchors, scatter_points, set_bone_weight, set_position, shape_delta, shrinkwrap, smooth_mesh, solidify_mesh, spherize, split_sharp_edges, stroke_sculpt, subdivision_surface, triangulate_mesh
- **Network** (4): arc_network, network_arc, network_node, network_patch
- **Patch & Surface** (5): assign_bezier_handles, coons_extrude_mesh, coons_inset_faces, coons_loop_cut, coons_patch
- **Primitives** (13): cone, cube, cylinder, dual_radial_segment, icosphere, mesh_disk, mesh_grid, quad_cylinder, segment_cap, silhouette_hull, sphere, torus, uv_sphere
- **Quad Layout** (14): arc_quantization, cross_field, grid_map_quads, integer_grid_map, layout_embedding, motorcycle_graph, newton_solver, patch_surfaces, quad_extract, quad_layout, refine_n_smooth, seamless_uv, split_feature_corners, tmesh_contract
- **Selection** (10): edge_paths_to_selection, extract_ring_region, loop_through_points, nearest_vertex, ring_regions, select_by_distance, select_by_normal, select_inside, spline_cut, spline_ring
- **Transform** (2): align_rotation_to_vector, transform_geometry
<!-- END-GENERATED: dsl-nodes -->
