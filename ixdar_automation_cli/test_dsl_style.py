"""Layout, diagnostic and file-safety regressions for the DSL tools."""

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from .dsl_style import diagnostics, layout, significant
from .cli_commands.dsl_style import dsl_format, dsl_lint, sources


class DslStyleTest(unittest.TestCase):
    def test_end_argument_does_not_close_the_group(self):
        source = """def unused() -> GEOMETRY_BUNDLE:
    line = curve_bezier(end=<1, 0, 0>)
    return(geometry=line.curve)
end
scene = cube()
"""
        self.assertIn("DSL107", [issue["rule"] for issue in diagnostics(source, "sample.dsl")])

    @patch("subprocess.check_output", side_effect=["abc123\n", b"feature.dsl\0", b"new.dsl\0"])
    def test_changed_includes_committed_and_untracked_files(self, git):
        with patch.object(Path, "is_file", return_value=True), patch.object(Path, "read_bytes", return_value=b""):
            self.assertEqual(["feature.dsl", "new.dsl"], [p.name for p, _ in sources("", True)])
        self.assertEqual(["git", "diff", "abc123"], git.call_args_list[1].args[0][:3])

    def test_layout(self):
        raw = """def build(x:FLOAT=1)->GEOMETRY_BUNDLE:
a=join_geometry(items=[
   cube(size=-1.000000001e-2).mesh,# ]
])
b=set_material(geometry=a.geometry,name="a # , \\"quote\\"",glsl="line one
  # second line")
return(geometry=b.geometry)
end
"""
        text = layout(raw)
        self.assertEqual(significant(raw), significant(text))
        self.assertEqual(layout(text), text)
        self.assertIn("        cube(size=-1.000000001e-2).mesh,  # ]", text)
        self.assertIn("    ])\n    b = set_material", text)
        self.assertIn("def build(x: FLOAT = 1) -> GEOMETRY_BUNDLE:", text)
        self.assertEqual(layout("x=cube()\r\n"), "x = cube()\r\n")
        self.assertEqual(layout("v=<1,-2,3+4>\n"), "v = <1, -2, 3 + 4>\n")

    def test_all_modelling_rules(self):
        source = """def _unused() -> GEOMETRY_BUNDLE:
    alias = shell()
    return(geometry=alias.geometry)
end
part1 = cube(size=0.123456789)
a = join_geometry(a=c.mesh,b=c.mesh)
b = join_geometry(a=a.geometry,b=c.mesh)
c1 = join_geometry(a=b.geometry,b=c.mesh)
nested = a(b=b(c=c(d=d())))
""" + "".join(
            f"p{i} = paint_wall(shape=transform_geometry(geometry=x.mesh,translation=<{i},0,1>).geometry)\n"
            for i in range(3)
        )
        found = diagnostics(source, "model.dsl")
        self.assertEqual({f"DSL10{i}" for i in range(1, 9)}, {d["rule"] for d in found})
        self.assertTrue(all(d["severity"] == "warning" and d["column"] > 0 and d["line"] > 0 for d in found))

    def test_regular_geometry_lists(self):
        def warnings(source):
            return [d for d in diagnostics(source, "row.dsl") if d["rule"] == "DSL109"]

        row = """row = join_geometry(items=[
    post(at=<-2, 0, 1>).geometry,
    post(at=<0, 0, 1>).geometry,
    post(at=<2, 0, 1>).geometry,
])
"""
        found = warnings(row)
        self.assertEqual([(2, 5, "warning")], [(d["line"], d["column"], d["severity"]) for d in found])
        self.assertFalse(warnings(row.replace("<2,", "<3,")))
        self.assertFalse(warnings(row.replace("post(at=<0", "beam(at=<0")))
        self.assertFalse(warnings(row.replace("    post(at=<-2", "    # dsl-ignore DSL109\n    post(at=<-2")))
        self.assertFalse(warnings("row = join_geometry(items=[post(x=i).geometry for i in range(4)])"))
        named = """a = cube(size=1)
b = cube(size=2)
c = cube(size=3)
row = join_geometry(items=[a.mesh, b.mesh, c.mesh])
"""
        self.assertEqual(1, len(warnings(named)))
        self.assertFalse(
            warnings(named.replace("row =", "def other() -> GEOMETRY_BUNDLE:\n    row =") + "end\n")
        )

    def test_exceptions_and_scope(self):
        source = """# dsl-ignore DSL102 -- calibrated camera
lens = 1.025134893
# part1 = join_geometry(a=x,b=y)
name = "part1 = 0.123456789"
def exported() -> GEOMETRY_BUNDLE:
    return(geometry=join_geometry(items=[x.mesh, y.mesh]).geometry)
end
"""
        self.assertEqual([], diagnostics(source, "lib.dsl"))
        found = diagnostics(source + "other = 1.234567890\n", "lib.dsl")
        self.assertEqual(["DSL102"], [d["rule"] for d in found])

    def test_check_write_and_invalid_batch(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "mesh.dsl"
            path.write_text("x=cube()")
            self.assertEqual(1, dsl_format(tmp, check=True).exit_code)
            self.assertEqual(1, dsl_lint(tmp, check=True).exit_code)
            broken = Path(tmp) / "y.dsl"
            broken.write_text('x = cube(size="bad)')
            self.assertEqual(2, dsl_format(tmp, write=True).exit_code)
            self.assertEqual("x=cube()", path.read_text())
            self.assertEqual(1, dsl_lint(tmp).exit_code)
            broken.write_text("x = cube()\n")
            self.assertEqual(0, dsl_format(tmp, write=True).exit_code)
            self.assertEqual("x = cube()\n", path.read_text())
            self.assertEqual([], dsl_format(tmp, write=True).payload["changed"])
            self.assertEqual(0, dsl_lint(tmp, check=True).exit_code)

    def test_bundled_sources_round_trip(self):
        root = Path(__file__).resolve().parents[1] / "ixdar-app/src/main/resources/dsl"
        for file in root.rglob("*.dsl"):
            with self.subTest(file=file):
                source = file.read_text()
                formatted = layout(source)
                self.assertEqual(layout(formatted), formatted)
