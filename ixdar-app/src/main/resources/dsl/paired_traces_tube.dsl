# DSL-149: a 3D curve from one stroke traced in two views. traces.svg is a two-cell template (Front, Right)
# holding the same stem twice, each polyline named data-pair="stem": the front stroke gives x and y, the
# right stroke z and y, matched along height (their shared axis) and drawn in opposite directions.
# svg_to_curves' paired output is the combined 3D curve; resample_curve evens its spacing and
# curve_to_mesh sweeps a tube along it.
traced = svg_to_curves(svg="dsl/paired_traces_tube/traces.svg")
even = resample_curve(curve=traced.paired, length=0.04)
stem = curve_to_mesh(curve=even.geometry, radius=0.05, resolution=16, fill_caps=true)
